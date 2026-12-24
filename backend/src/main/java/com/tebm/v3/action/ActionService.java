package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.Area;
import com.tebm.v3.action.ActionDtos.AttackPreview;
import com.tebm.v3.action.ActionDtos.AttackRequest;
import com.tebm.v3.action.ActionDtos.AttackResponse;
import com.tebm.v3.action.ActionDtos.AttackRoll;
import com.tebm.v3.action.ActionDtos.OptionsResponse;
import com.tebm.v3.action.ActionDtos.RollMode;
import com.tebm.v3.action.ActionDtos.SpellPreview;
import com.tebm.v3.action.ActionDtos.SpellRequest;
import com.tebm.v3.action.ActionDtos.SpellTarget;
import com.tebm.v3.action.ActionDtos.SpellOption;
import com.tebm.v3.action.ActionDtos.Turn;
import com.tebm.v3.action.ActionDtos.TurnAction;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.character.CharacterRules;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Stance;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Ações de combate. Os dados são físicos: aqui entram os resultados e saem as consequências. */
@Service
public class ActionService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final ChronicleService chronicle;
    private final Arsenal arsenal;
    private final Attacks attacks;

    ActionService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle, Arsenal arsenal,
                  Attacks attacks) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.chronicle = chronicle;
        this.arsenal = arsenal;
        this.attacks = attacks;
    }

    @Transactional(readOnly = true)
    public OptionsResponse options(UUID sceneId, UUID tokenId) {
        Token token = tokens.require(sceneId, tokenId);
        TurnBudget budget = budget(scenes.require(sceneId), token);
        List<AttackOption> options = attacks.of(token).stream().map(o -> o.blocked(budget.refusal(o))).toList();
        List<SpellOption> spells = token.getSpells().stream().map(arsenal::findSpell).filter(Objects::nonNull)
                .map(s -> new SpellOption(s, spellRefusal(token, s, budget))).toList();
        return new OptionsResponse(options, spells, budget.kiMax() == 0 && !budget.charged() ? null : new Turn(
                token.getTurnUse().action() != null, token.getTurnUse().attacksLeft(), budget.attacksPerAction(),
                token.getTurnUse().bonusUsed(), token.getTurnUse().reactionUsed(), budget.kiMax() - token.getKiUsed(),
                budget.kiMax()));
    }

    private TurnBudget budget(Scene scene, Token token) {
        return new TurnBudget(scene, token, attacks.characterOf(token));
    }

    private String spellRefusal(Token token, Spell spell, TurnBudget budget) {
        PlayerCharacter character = attacks.characterOf(token);
        String sheet = character == null ? null
                : CharacterRules.spellRefusal(character.getSheet(), character.getLevel(), spell);
        return sheet != null ? sheet : budget.refusal(spell);
    }

    private static void requireAllowed(String refusal) {
        if (refusal != null) {
            throw new RuleViolationException(refusal + ".");
        }
    }

    /**
     * Uma ida por etapa: sem d20 devolve a prévia; com d20 devolve acerto ou erro. O erro encerra a ação;
     * o acerto só é aplicado quando chega damageDice.
     */
    @Transactional
    public AttackResponse attack(UUID sceneId, AttackRequest r) {
        Scene scene = scenes.require(sceneId);
        Token attacker = tokens.require(sceneId, r.attackerId());
        Token target = tokens.require(sceneId, r.targetId());
        Spell spell = r.spellId() == null ? null : arsenal.spell(r.spellId());
        AttackOption option = spell != null ? AttackOption.plain(spellAttack(attacker, spell, r.slotLevel()))
                : weaponAttack(attacker, r.attack());
        TurnBudget budget = budget(scene, attacker);
        String refusal = spell != null ? spellRefusal(attacker, spell, budget) : budget.refusal(option);
        AttackPreview preview = AttackRules.preview(scene, attacker, target,
                tokens.findBySceneIdOrderByCreatedAt(sceneId), option, r.cover(), r.forceMode());
        if (refusal != null) {
            preview = preview.refused(refusal);
        }
        if (r.d20() == null || r.d20().isEmpty()) {
            return new AttackResponse(preview, null, null, null);
        }
        if (!preview.allowed()) {
            throw new RuleViolationException(preview.reason() + ".");
        }
        if (r.d20().size() != (preview.mode() == RollMode.NORMAL ? 1 : 2)) {
            throw new RuleViolationException(preview.mode() == RollMode.NORMAL
                    ? "Informe um d20." : "Com vantagem ou desvantagem, informe os dois d20.");
        }
        AttackRoll roll = AttackRules.roll(preview, target, r.d20());
        String text = attacker.getName() + " atacou " + target.getName() + " com " + option.attack().name()
                + " (" + roll.total() + "): ";
        if (!roll.hit()) {
            requireSlot(attacker, spell, r.slotLevel(), r.spendSlot());
            chronicle.record(scene, text + (roll.d20() == 1 ? "falha crítica." : "errou."), attacker);
            commit(attacker, spell, r.slotLevel(), r.spendSlot());
            spend(budget, option, spell);
            return new AttackResponse(preview, roll, null, null);
        }
        if (r.damageDice() == null && roll.dice() != null) {
            return new AttackResponse(preview, roll, null, null);
        }
        requireSlot(attacker, spell, r.slotLevel(), r.spendSlot());
        int damage = Math.max(0, (r.damageDice() == null ? 0 : r.damageDice()) + roll.damageBonus());
        chronicle.record(scene, text + (roll.critical() ? "acerto crítico! " : "acertou. ")
                + TokenService.damageMessage(target, damage, roll.critical()), attacker, target);
        commit(attacker, spell, r.slotLevel(), r.spendSlot());
        spend(budget, option, spell);
        target.damage(damage, roll.critical());
        return new AttackResponse(preview, roll, damage, null);
    }

    private static void spend(TurnBudget budget, AttackOption option, Spell spell) {
        if (spell != null) {
            budget.spend(spell);
        } else {
            budget.spend(option);
        }
    }

    @Transactional(readOnly = true)
    public SpellPreview previewSpell(UUID sceneId, SpellRequest r) {
        return spellPreview(scenes.require(sceneId), tokens.require(sceneId, r.casterId()), r);
    }

    @Transactional
    public void cast(UUID sceneId, SpellRequest r) {
        Scene scene = scenes.require(sceneId);
        Token caster = tokens.require(sceneId, r.casterId());
        Spell spell = arsenal.spell(r.spellId());
        SpellPreview preview = spellPreview(scene, caster, r);
        if (!preview.allowed()) {
            throw new RuleViolationException(preview.reason() + ".");
        }
        requireSlot(caster, spell, r.slotLevel(), r.spendSlot());
        TurnBudget budget = budget(scene, caster);
        boolean applies = preview.dice() != null && r.dice() != null;
        int rolled = applies ? r.dice() + preview.diceBonus() : 0;
        Map<UUID, Integer> saves = r.saves() == null ? Map.of() : r.saves();

        StringBuilder text = new StringBuilder(caster.getName() + " conjurou " + spell.name() + ".");
        List<Token> touched = new ArrayList<>(List.of(caster));
        List<Runnable> effects = new ArrayList<>();
        for (SpellTarget t : preview.targets()) {
            Token target = t.tokenId().equals(caster.getId()) ? caster : tokens.require(sceneId, t.tokenId());
            Boolean saved = null;
            if (spell.saveAbility() != null) {
                Integer d20 = saves.get(t.tokenId());
                if (d20 == null && !t.autoFail()) {
                    throw new RuleViolationException("Informe a resistência de " + t.name() + ".");
                }
                saved = !t.autoFail() && d20 + t.saveBonus() >= preview.saveDc();
                text.append(' ').append(t.name()).append(saved ? " resistiu." : " falhou na resistência.");
            }
            if (!touched.contains(target)) {
                touched.add(target);
            }
            if (!applies) {
                continue;
            }
            if (spell.healing()) {
                text.append(' ').append(t.name()).append(" recuperou ")
                        .append(Math.min(rolled, target.getMaxHitPoints() - target.getHitPoints())).append(" PV.");
                effects.add(() -> target.heal(rolled));
            } else {
                int damage = !Boolean.TRUE.equals(saved) ? rolled : spell.halfOnSave() ? rolled / 2 : 0;
                if (damage > 0) {
                    text.append(' ').append(TokenService.damageMessage(target, damage, false));
                    effects.add(() -> target.damage(damage, false));
                }
            }
        }
        if (!applies && spell.saveAbility() == null && !preview.targets().isEmpty()) {
            text.append(" Alvos: ").append(String.join(", ",
                    preview.targets().stream().map(SpellTarget::name).toList())).append('.');
        }
        chronicle.record(scene, text.toString(), touched.toArray(Token[]::new));
        commit(caster, spell, r.slotLevel(), r.spendSlot());
        budget.spend(spell);
        effects.forEach(Runnable::run);
    }

    @Transactional
    public void turnAction(UUID sceneId, UUID tokenId, TurnAction action) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        String incapacity = AttackRules.incapacity(token);
        if (action != TurnAction.LONG_REST && action != TurnAction.SHORT_REST && incapacity != null) {
            throw new RuleViolationException(incapacity + ".");
        }
        TurnBudget budget = budget(scene, token);
        boolean maneuver = action == TurnAction.DASH || action == TurnAction.DODGE || action == TurnAction.DISENGAGE;
        if (maneuver) {
            requireAllowed(budget.refusalForManeuver(action == TurnAction.DODGE));
        }
        switch (action) {
            case DASH -> {
                chronicle.record(scene, token.getName() + " usou Disparada.", token);
                token.dash();
            }
            case DODGE -> {
                chronicle.record(scene, token.getName() + " está se esquivando.", token);
                token.takeStance(Stance.ESQUIVANDO);
            }
            case DISENGAGE -> {
                chronicle.record(scene, token.getName() + " desengajou.", token);
                token.takeStance(Stance.DESENGAJADO);
            }
            case STAND_UP -> standUp(scene, token);
            case LONG_REST -> {
                if (scene.inCombat()) {
                    throw new RuleViolationException("Não dá para descansar no meio do combate.");
                }
                chronicle.record(scene, token.getName() + " fez um descanso longo.", token);
                token.longRest();
            }
            case SHORT_REST -> {
                if (scene.inCombat()) {
                    throw new RuleViolationException("Não dá para descansar no meio do combate.");
                }
                chronicle.record(scene, token.getName() + " fez um descanso curto.", token);
                token.shortRest();
            }
            // Surto de Ação, Velocidade e o que mais o Mestre autorizar
            case EXTRA_ACTION -> {
                chronicle.record(scene, token.getName() + " ganhou uma ação extra.", token);
                token.setTurnUse(token.getTurnUse().withAction(null));
            }
        }
        if (maneuver) {
            budget.spendManeuver(action == TurnAction.DODGE);
        }
    }

    /** Levantar-se custa metade do deslocamento e não é possível com deslocamento 0. */
    private void standUp(Scene scene, Token token) {
        if (!token.getConditions().contains(Condition.CAIDO)) {
            throw new RuleViolationException(token.getName() + " não está caído.");
        }
        double cost = token.getSpeedM() / 2;
        if (token.getConditions().stream().anyMatch(Condition::preventsMovement) || token.getSpeedM() == 0) {
            throw new RuleViolationException(token.getName() + " não consegue se levantar com deslocamento 0.");
        }
        if (scene.inCombat() && token.getMovementUsedM() + cost > token.movementAllowanceM() + 0.001) {
            throw new RuleViolationException("Levantar-se custa " + AttackRules.metres(cost)
                    + " m e não sobra movimento para isso.");
        }
        chronicle.record(scene, token.getName() + " se levantou.", token);
        Set<Condition> left = new HashSet<>(token.getConditions());
        left.remove(Condition.CAIDO);
        token.setConditions(left);
        if (scene.inCombat()) {
            token.setMovementUsedM(token.getMovementUsedM() + cost);
        }
    }

    @Transactional
    public void deathSave(UUID sceneId, UUID tokenId, int d20) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        if (token.getHitPoints() > 0 || token.isDead() || token.isStable()) {
            throw new RuleViolationException(token.getName() + " não precisa resistir à morte agora.");
        }
        chronicle.record(scene, token.getName() + " resistiu à morte com " + d20 + ": "
                + (d20 == 20 ? "voltou com 1 PV." : d20 >= 10 ? "sucesso." : d20 == 1 ? "dois fracassos." : "fracasso."),
                token);
        token.deathSave(d20);
    }

    @Transactional
    public void concentrationSave(UUID sceneId, UUID tokenId, int d20) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        if (token.getConcentrationDc() == null) {
            throw new RuleViolationException("Não há teste de concentração pendente.");
        }
        int total = d20 + token.saveBonus("CON");
        boolean kept = total >= token.getConcentrationDc();
        chronicle.record(scene, token.getName() + (kept ? " manteve" : " perdeu") + " a concentração em "
                + token.getConcentration() + " (" + total + " contra CD " + token.getConcentrationDc() + ").", token);
        if (kept) {
            token.concentrationKept();
        } else {
            token.stopConcentrating();
        }
    }

    @Transactional
    public void endConcentration(UUID sceneId, UUID tokenId) {
        Token token = tokens.require(sceneId, tokenId);
        if (token.getConcentration() != null) {
            chronicle.record(scenes.require(sceneId),
                    token.getName() + " encerrou " + token.getConcentration() + ".", token);
            token.stopConcentrating();
        }
    }

    @Transactional
    public void setSlots(UUID sceneId, UUID tokenId, int level, int used) {
        Token token = tokens.require(sceneId, tokenId);
        chronicle.record(scenes.require(sceneId), token.getName() + " ajustou espaços de magia.", token);
        token.setSlotsUsed(level, used);
    }

    private SpellPreview spellPreview(Scene scene, Token caster, SpellRequest r) {
        Spell spell = arsenal.spell(r.spellId());
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(scene.getId());
        Area area = AreaRules.area(spell, caster, r.x(), r.y());
        double distance = Math.hypot(r.x() - caster.getX(), r.y() - caster.getY());
        List<Token> targets;
        if (area != null) {
            targets = all.stream().filter(t -> !t.isDead() && AreaRules.hits(area, t, caster))
                    .filter(t -> r.targetIds() == null || r.targetIds().contains(t.getId())).toList();
        } else {
            Set<UUID> chosen = r.targetIds() == null ? Set.of() : new LinkedHashSet<>(r.targetIds());
            targets = all.stream().filter(t -> chosen.contains(t.getId())).toList();
            distance = targets.stream().filter(t -> !t.getId().equals(caster.getId()))
                    .mapToDouble(t -> AttackRules.distance(scene, caster, t)).max().orElse(0);
        }
        String reason = AttackRules.incapacity(caster);
        if (reason == null) {
            reason = spellRefusal(caster, spell, budget(scene, caster));
        }
        boolean ranged = spell.rangeM() != null && !(area != null && spell.fromCaster())
                && !(area != null && (area.shape() == Spell.Shape.CONE || area.shape() == Spell.Shape.LINE));
        if (reason == null && ranged && distance > spell.rangeM() + 0.01) {
            reason = "Fora de alcance: " + AttackRules.metres(Math.round(distance * 10) / 10.0) + " m de "
                    + AttackRules.metres(spell.rangeM()) + " m";
        }
        String ends = spell.concentration() && caster.getConcentration() != null ? caster.getConcentration() : null;
        return new SpellPreview(spell.name(), Math.round(distance * 10) / 10.0, reason == null, reason, area,
                targets.stream().map(t -> spellTarget(spell, t)).toList(), spell.saveAbility(), caster.spellSaveDc(),
                spell.halfOnSave(), dice(spell, caster, r.slotLevel()),
                spell.flatBonus() + (spell.addsAbilityModifier() ? caster.getAbilities().modifier(caster.spellAbility()) : 0),
                spell.damageType(), spell.healing(), ends);
    }

    private static SpellTarget spellTarget(Spell spell, Token t) {
        if (spell.saveAbility() == null) {
            return new SpellTarget(t.getId(), t.getName(), null, false, null);
        }
        boolean physical = spell.saveAbility().equals("FOR") || spell.saveAbility().equals("DES");
        boolean autoFail = physical && (t.getHitPoints() == 0 || t.getConditions().stream().anyMatch(c ->
                c == Condition.ATORDOADO || c == Condition.INCONSCIENTE || c == Condition.PARALISADO
                        || c == Condition.PETRIFICADO));
        String note = autoFail ? "Falha automática"
                : spell.saveAbility().equals("DES") && t.getConditions().contains(Condition.IMPEDIDO) ? "Desvantagem: impedido"
                : spell.saveAbility().equals("DES") && t.getStance() == Stance.ESQUIVANDO ? "Vantagem: esquivando" : null;
        return new SpellTarget(t.getId(), t.getName(), t.saveBonus(spell.saveAbility()), autoFail, note);
    }

    /** Dados da magia no nível em que está sendo conjurada. */
    static String dice(Spell spell, Token caster, Integer slotLevel) {
        if (spell.dice() == null || spell.scalingDice() == null) {
            return spell.dice();
        }
        int level = caster.getLevel();
        int steps = spell.level() == 0
                ? (level >= 5 ? 1 : 0) + (level >= 11 ? 1 : 0) + (level >= 17 ? 1 : 0)
                : Math.max(0, (slotLevel == null ? spell.level() : slotLevel) - spell.level());
        if (steps == 0) {
            return spell.dice();
        }
        String[] base = spell.dice().split("d");
        String[] more = spell.scalingDice().split("d");
        int extra = Integer.parseInt(more[0]) * steps;
        return base[1].equals(more[1])
                ? Integer.parseInt(base[0]) + extra + "d" + base[1]
                : spell.dice() + " + " + extra + "d" + more[1];
    }

    private AttackOption weaponAttack(Token attacker, Integer index) {
        List<AttackOption> options = attacks.of(attacker);
        if (index == null || index < 0 || index >= options.size()) {
            throw new RuleViolationException("Escolha um ataque da ficha.");
        }
        return options.get(index);
    }

    private static Attack spellAttack(Token attacker, Spell spell, Integer slotLevel) {
        if (!spell.attackRoll()) {
            throw new RuleViolationException(spell.name() + " não usa jogada de ataque.");
        }
        boolean touch = spell.rangeM() != null && spell.rangeM() <= 1.5;
        return new Attack(spell.name(), touch ? 1.5 : null, touch ? null : spell.rangeM(), null,
                attacker.spellAttackBonus(), dice(spell, attacker, slotLevel), spell.flatBonus(), spell.damageType());
    }

    private static void requireSlot(Token caster, Spell spell, Integer slotLevel, boolean spend) {
        if (spell == null || spell.level() == 0 || !spend) {
            return;
        }
        int level = slotLevel == null ? spell.level() : slotLevel;
        if (level < spell.level()) {
            throw new RuleViolationException(spell.name() + " exige um espaço de " + spell.level() + "º nível ou maior.");
        }
        if (caster.slotsUsed(level) >= caster.slotsMax(level)) {
            throw new RuleViolationException(caster.getName() + " não tem espaço de " + level + "º nível disponível.");
        }
    }

    private static void commit(Token caster, Spell spell, Integer slotLevel, boolean spend) {
        if (spell == null) {
            return;
        }
        if (spell.level() > 0 && spend) {
            int level = slotLevel == null ? spell.level() : slotLevel;
            caster.setSlotsUsed(level, caster.slotsUsed(level) + 1);
        }
        if (spell.concentration()) {
            caster.concentrateOn(spell.name());
        }
    }
}
