package com.tebm.v3.action;

import java.util.stream.Collectors;
import com.tebm.v3.token.Defenses;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.action.Riders.Rider;
import com.tebm.v3.action.ActionDtos.PowerOption;
import com.tebm.v3.action.ActionDtos.DamagePart;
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
import com.tebm.v3.cue.Cue;
import com.tebm.v3.cue.Cues;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.power.Power;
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
import java.util.EnumMap;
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
    private final Powers powers;
    private final Cues cues;

    ActionService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle, Arsenal arsenal,
                  Attacks attacks, Powers powers, Cues cues) {
        this.cues = cues;
        this.powers = powers;
        this.scenes = scenes;
        this.tokens = tokens;
        this.chronicle = chronicle;
        this.arsenal = arsenal;
        this.attacks = attacks;
    }

    @Transactional(readOnly = true)
    public OptionsResponse options(UUID sceneId, UUID tokenId) {
        Token token = tokens.require(sceneId, tokenId);
        Scene scene = scenes.require(sceneId);
        TurnBudget budget = budget(scene, token);
        PlayerCharacter character = attacks.characterOf(token);
        Map<TurnAction, String> maneuvers = new EnumMap<>(TurnAction.class);
        for (TurnAction action : TurnAction.values()) {
            String reason = refusal(scene, token, budget, action);
            if (reason != null) {
                maneuvers.put(action, reason);
            }
        }
        List<AttackOption> options = attacks.of(token).stream().map(o -> o.blocked(budget.refusal(o))).toList();
        List<SpellOption> spells = token.getSpells().stream().map(arsenal::findSpell).filter(Objects::nonNull)
                .map(s -> new SpellOption(s, spellRefusal(token, s, budget))).toList();
        return new OptionsResponse(options, spells, budget.kiMax() == 0 && !budget.charged() ? null : new Turn(
                token.getTurnUse().action() != null, token.getTurnUse().attacksLeft(), budget.attacksPerAction(),
                token.getTurnUse().bonusUsed(), token.getTurnUse().reactionUsed(), budget.kiMax() - token.getKiUsed(),
                budget.kiMax()),
                powers.of(token, attacks.characterOf(token)).stream().map(p -> new PowerOption(p,
                        p.pool() == null ? 0 : token.resourceUsed(p.pool().id()), PowerService.refusal(token, p, p.cost(), budget))).toList(), powers.unlinked(token),
                maneuvers, ItemUseService.options(token, character, budget));
    }

    private TurnBudget budget(Scene scene, Token token) {
        return new TurnBudget(scene, token, attacks.characterOf(token));
    }

    private String spellRefusal(Token token, Spell spell, TurnBudget budget) {
        ActiveEffect block = token.getEffects().stream().filter(ActiveEffect::blocksSpells).findFirst().orElse(null);
        if (block != null) {
            return "Não dá para conjurar sob " + block.name();
        }
        PlayerCharacter character = attacks.characterOf(token);
        String sheet = character == null ? null
                : CharacterRules.spellRefusal(character.outfit(), character.getLevel(), spell);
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
        PlayerCharacter character = attacks.characterOf(attacker);
        AttackOption option = spell != null ? AttackOption.spell(spellAttack(attacker, spell, r.slotLevel()))
                : weaponAttack(attacker, r.attack());
        TurnBudget budget = budget(scene, attacker);
        String refusal = spell != null ? spellRefusal(attacker, spell, budget) : budget.refusal(option);
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        AttackPreview preview = AttackRules.preview(scene, attacker, target, all, option, r.cover(), r.forceMode(),
                Riders.criticalFrom(character, option));
        if (refusal != null) {
            preview = preview.refused(refusal);
        }
        if (r.d20() == null || r.d20().isEmpty()) {
            return new AttackResponse(preview, null, null, null, null);
        }
        if (!preview.allowed()) {
            throw new RuleViolationException(preview.reason() + ".");
        }
        if (r.d20().size() != (preview.mode() == RollMode.NORMAL ? 1 : 2)) {
            throw new RuleViolationException(preview.mode() == RollMode.NORMAL
                    ? "Informe um d20." : "Com vantagem ou desvantagem, informe os dois d20.");
        }
        AttackRoll roll = AttackRules.roll(preview, attacker, target, r.d20());
        String text = attacker.getName() + " atacou " + target.getName() + " com " + option.attack().name()
                + " (" + roll.total() + "): ";
        if (!roll.hit()) {
            requireSlot(attacker, spell, r.slotLevel(), r.spendSlot());
            chronicle.record(scene, text + (roll.d20() == 1 ? "falha crítica." : "errou."), attacker);
            commit(attacker, spell, r.slotLevel(), r.spendSlot());
            spend(budget, option, spell);
            attacker.attacked();
            cues.play(sceneId, strike(spell, preview, attacker, target, Cue.Outcome.MISS));
            return new AttackResponse(preview, roll, null, null, null);
        }
        boolean ownTurn = budget.ownTurn();
        List<Rider> riders = Riders.of(character, attacker, target, option, preview.melee(), preview.mode(),
                        AttackRules.flanked(scene, attacker, target, all), roll.critical()).stream()
                .filter(x -> !(x.once() && ownTurn && attacker.getTurnUse().once().contains(x.id()))).toList();
        List<DamagePart> parts = parts(preview, roll, option, riders, target.currentDefenses(), r.forceFactor());
        if (effortless(attacker)) {
            parts = parts.stream().map(p -> new DamagePart(p.id(), p.label(), null, p.bonus() + Power.maximum(p.dice()), p.type(), p.factor(),
                    p.optional(), p.selected())).toList();
        }
        roll = roll.with(parts);
        if (r.damageDice() == null && parts.stream().anyMatch(p -> p.dice() != null || p.optional())) {
            return new AttackResponse(preview, roll, null, null, null);
        }
        requireSlot(attacker, spell, r.slotLevel(), r.spendSlot());
        Map<String, Integer> extra = r.extraDamage() == null ? Map.of() : r.extraDamage();
        List<Rider> used = riders.stream().filter(x -> x.optional() && extra.containsKey(x.id())).toList();
        if (used.stream().filter(x -> x.slot() > 0).count() > 1) {
            throw new RuleViolationException("Um espaço de magia por Destruição Divina.");
        }
        int damage = 0;
        for (DamagePart p : parts) {
            int dice = p == parts.getFirst() ? r.damageDice() == null ? 0 : r.damageDice() : extra.getOrDefault(p.id(), 0);
            if (!p.optional() || extra.containsKey(p.id())) {
                damage += (int) (Math.max(0, dice + p.bonus()) * p.factor());
            }
        }
        String defenses = r.forceFactor() != null ? "" : String.join("", parts.stream()
                .filter(p -> !p.optional() || extra.containsKey(p.id())).filter(p -> p.factor() != 1)
                .map(p -> TokenService.defenseMessage(p.factor(), p.type())).distinct().toList());
        chronicle.record(scene, text + (roll.critical() ? "acerto crítico! " : "acertou. ")
                + String.join("", used.stream().map(x -> x.label() + ". ").toList())
                + TokenService.damageMessage(target, damage, roll.critical()) + defenses, attacker, target);
        commit(attacker, spell, r.slotLevel(), r.spendSlot());
        spend(budget, option, spell);
        attacker.attacked();
        for (Rider x : used) {
            if (x.pool() != null) {
                attacker.setResourceUsed(x.pool(), attacker.resourceUsed(x.pool()) + 1);
            }
            if (x.slot() > 0) {
                attacker.setSlotsUsed(x.slot(), attacker.slotsUsed(x.slot()) + 1);
            }
        }
        if (scene.inCombat() && ownTurn) {
            attacker.setTurnUse(attacker.getTurnUse().withOnce(used.stream().filter(Rider::once).map(Rider::id)
                    .collect(Collectors.toSet())));
        }
        target.damage(damage, roll.critical());
        cues.play(sceneId, strike(spell, preview, attacker, target, roll.critical() ? Cue.Outcome.CRITICAL : Cue.Outcome.HIT));
        return new AttackResponse(preview, roll, damage, target.isDead() ? null : effect(attacker, option), null);
    }

    /** Veneno, paralisia e o que mais vier junto do golpe da criatura. */
    private String effect(Token attacker, AttackOption option) {
        String name = "Efeito de " + option.attack().name();
        return powers.of(attacker, attacks.characterOf(attacker)).stream().filter(p -> p.name().equalsIgnoreCase(name))
                .map(Power::id).findFirst().orElse(null);
    }

    private static Cue strike(Spell spell, AttackPreview preview, Token attacker, Token target, Cue.Outcome outcome) {
        Cue.Kind kind = spell != null ? Cue.Kind.SPELL : preview.melee() ? Cue.Kind.MELEE : Cue.Kind.RANGED;
        return Cue.of(kind, attacker.getId(), preview.damageType(), false, null,
                List.of(new Cue.Target(target.getId(), outcome)));
    }

    /**
     * Parcelas do dano. O ataque de tipos misturados ("cortante + fogo") só se divide quando as defesas do alvo tratam
     * os tipos de modo diferente.
     */
    private static List<DamagePart> parts(AttackPreview preview, AttackRoll roll, AttackOption option, List<Rider> riders,
                                          Defenses defenses, Double forced) {
        List<DamagePart> parts = new ArrayList<>();
        String type = preview.damageType();
        Double whole = forced != null ? forced : defenses.factor(type, option.magical());
        String[] dice = roll.dice() == null ? new String[0] : roll.dice().split(" \\+ ");
        String[] types = type == null ? new String[0] : type.split(" \\+ ");
        if (whole != null || dice.length != types.length) {
            parts.add(new DamagePart("ataque", preview.name(), roll.dice(), roll.damageBonus(), type, whole == null ? 1 : whole, false, true));
        } else {
            for (int i = 0; i < dice.length; i++) {
                parts.add(new DamagePart(i == 0 ? "ataque" : "ataque-" + i, preview.name(), dice[i], i == 0 ? roll.damageBonus() : 0,
                        types[i], defenses.factor(types[i], option.magical()), false, true));
            }
        }
        for (Rider x : riders) {
            boolean doubled = roll.critical() && !x.id().equals("brutal");
            // Radiante e outros tipos vindos de poderes são mágicos; os do tipo da arma seguem a arma.
            Double factor = forced != null ? forced : defenses.factor(x.type(), option.magical());
            parts.add(new DamagePart(x.id(), x.label(), doubled ? AttackRules.doubled(x.dice()) : x.dice(), 0, x.type(),
                    factor == null ? 1 : factor, x.optional(), x.selected()));
        }
        return parts;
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
        // Divindades maiores não rolam dano: a prévia vem sem dados e com o máximo no bônus.
        boolean applies = preview.dice() != null ? r.dice() != null : effortless(caster) && !spell.healing() && spell.dice() != null;
        int rolled = !applies ? 0 : preview.diceBonus() + (preview.dice() == null ? 0 : r.dice());
        Map<UUID, Integer> saves = r.saves() == null ? Map.of() : r.saves();

        StringBuilder text = new StringBuilder(caster.getName() + " conjurou " + spell.name() + ".");
        List<Token> touched = new ArrayList<>(List.of(caster));
        List<Runnable> effects = new ArrayList<>();
        List<Cue.Target> struck = new ArrayList<>();
        for (SpellTarget t : preview.targets()) {
            Token target = t.tokenId().equals(caster.getId()) ? caster : tokens.require(sceneId, t.tokenId());
            Boolean saved = null;
            if (spell.saveAbility() != null) {
                Integer d20 = saves.get(t.tokenId());
                if (d20 == null && !t.autoFail()) {
                    throw new RuleViolationException("Informe a resistência de " + t.name() + ".");
                }
                saved = !t.autoFail() && target.natural(d20) + t.saveBonus() >= preview.saveDc();
                text.append(' ').append(t.name()).append(saved ? " resistiu." : " falhou na resistência.");
            }
            if (!touched.contains(target)) {
                touched.add(target);
            }
            struck.add(new Cue.Target(target.getId(), Boolean.TRUE.equals(saved) ? Cue.Outcome.SAVED
                    : !applies ? Cue.Outcome.AFFECTED : spell.healing() ? Cue.Outcome.HEALED : Cue.Outcome.HIT));
            if (!applies) {
                continue;
            }
            if (spell.healing()) {
                text.append(' ').append(t.name()).append(" recuperou ")
                        .append(Math.min(rolled, target.getMaxHitPoints() - target.getHitPoints())).append(" PV.");
                effects.add(() -> target.heal(rolled));
            } else {
                int base = !Boolean.TRUE.equals(saved) ? rolled : spell.halfOnSave() ? rolled / 2 : 0;
                double factor = r.ignoreDefenses() ? 1 : t.factor();
                int damage = (int) (base * factor);
                if (base > 0) {
                    text.append(' ').append(TokenService.damageMessage(target, damage, false))
                            .append(TokenService.defenseMessage(factor, spell.damageType()));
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
        cues.play(sceneId, Cue.of(Cue.Kind.SPELL, caster.getId(), spell.damageType(), spell.healing(), preview.area(), struck));
    }

    @Transactional
    public void turnAction(UUID sceneId, UUID tokenId, TurnAction action) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        TurnBudget budget = budget(scene, token);
        requireAllowed(refusal(scene, token, budget, action));
        boolean maneuver = action == TurnAction.DASH || action == TurnAction.DODGE || action == TurnAction.DISENGAGE;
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
                chronicle.record(scene, token.getName() + " fez um descanso longo.", token);
                token.longRest();
            }
            case SHORT_REST -> {
                chronicle.record(scene, token.getName() + " fez um descanso curto.", token);
                token.shortRest(powers.shortRestPools(token, attacks.characterOf(token)));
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

    /** Por que a ação não cabe agora; null quando cabe. A mesa usa isto para desligar o botão antes do clique. */
    private static String refusal(Scene scene, Token token, TurnBudget budget, TurnAction action) {
        if (action == TurnAction.LONG_REST || action == TurnAction.SHORT_REST) {
            return scene.inCombat() ? "Não dá para descansar no meio do combate" : null;
        }
        String incapacity = AttackRules.incapacity(token);
        if (incapacity != null) {
            return incapacity;
        }
        return switch (action) {
            case DASH, DODGE, DISENGAGE -> budget.refusalForManeuver(action == TurnAction.DODGE);
            case STAND_UP -> standUpRefusal(scene, token);
            default -> null;
        };
    }

    private static String standUpRefusal(Scene scene, Token token) {
        if (!token.getConditions().contains(Condition.CAIDO)) {
            return token.getName() + " não está caído";
        }
        double cost = token.currentSpeedM() / 2;
        if (token.getConditions().stream().anyMatch(Condition::preventsMovement) || cost == 0) {
            return token.getName() + " não consegue se levantar com deslocamento 0";
        }
        return scene.inCombat() && token.getMovementUsedM() + cost > token.movementAllowanceM() + 0.001
                ? "Levantar-se custa " + AttackRules.metres(cost) + " m e não sobra movimento para isso" : null;
    }

    /** Levantar-se custa metade do deslocamento e não é possível com deslocamento 0. */
    private void standUp(Scene scene, Token token) {
        double cost = token.currentSpeedM() / 2;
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
        int total = token.natural(d20) + token.saveBonus("CON");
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

    private static boolean effortless(Token token) {
        return token.divinity() != null && token.divinity().effortless();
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
        String ability = spellAbility(caster, spell);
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
        String dice = dice(spell, caster, r.slotLevel());
        if (dice != null && !spell.healing() && caster.divinity() != null && caster.divinity().has("poderio-divino")) {
            dice += " + " + (effortless(caster) ? "3d10" : "2d8");
        }
        boolean maximum = effortless(caster) && !spell.healing();
        String ends = spell.concentration() && caster.getConcentration() != null ? caster.getConcentration() : null;
        return new SpellPreview(spell.name(), Math.round(distance * 10) / 10.0, reason == null, reason, area,
                targets.stream().map(t -> spellTarget(spell, t)).toList(), spell.saveAbility(), 8 + caster.spellAttackBonus(ability),
                spell.halfOnSave(), maximum ? null : dice,
                spell.flatBonus() + (maximum ? Power.maximum(dice) : 0) + (spell.addsAbilityModifier() ? caster.getAbilities().modifier(ability) : 0),
                spell.damageType(), spell.healing(), ends);
    }

    /** Em multiclasse, cada magia usa a habilidade da classe que a conhece. */
    private String spellAbility(Token caster, Spell spell) {
        PlayerCharacter character = attacks.characterOf(caster);
        String ability = character == null ? null
                : CharacterRules.spellAbility(character.outfit(), character.getLevel(), spell);
        return ability == null ? caster.spellAbility() : ability;
    }

    private static SpellTarget spellTarget(Spell spell, Token t) {
        Double known = spell.healing() ? Double.valueOf(1) : t.currentDefenses().factor(spell.damageType(), true);
        double factor = known == null ? 1 : known;
        if (spell.saveAbility() == null) {
            return new SpellTarget(t.getId(), t.getName(), null, false, null, factor);
        }
        boolean physical = spell.saveAbility().equals("FOR") || spell.saveAbility().equals("DES");
        boolean autoFail = physical && (t.getHitPoints() == 0 || t.getConditions().stream().anyMatch(c ->
                c == Condition.ATORDOADO || c == Condition.INCONSCIENTE || c == Condition.PARALISADO
                        || c == Condition.PETRIFICADO));
        String note = autoFail ? "Falha automática" : AttackRules.saveNote(t, spell.saveAbility(), true);
        return new SpellTarget(t.getId(), t.getName(), t.saveBonus(spell.saveAbility()), autoFail, note, factor);
    }

    /** Dados da magia no nível em que está sendo conjurada. */
    static String dice(Spell spell, Token caster, Integer slotLevel) {
        if (spell.dice() == null || spell.scalingDice() == null) {
            return spell.dice();
        }
        int level = Math.max(caster.getLevel(), caster.getCasting() == null ? 0 : caster.getCasting().level());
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

    private Attack spellAttack(Token attacker, Spell spell, Integer slotLevel) {
        if (!spell.attackRoll()) {
            throw new RuleViolationException(spell.name() + " não usa jogada de ataque.");
        }
        boolean touch = spell.rangeM() != null && spell.rangeM() <= 1.5;
        return new Attack(spell.name(), touch ? 1.5 : null, touch ? null : spell.rangeM(), null,
                attacker.spellAttackBonus(spellAbility(attacker, spell)), dice(spell, attacker, slotLevel), spell.flatBonus(), spell.damageType());
    }

    private static void requireSlot(Token caster, Spell spell, Integer slotLevel, boolean spend) {
        if (spell == null || spell.level() == 0 || !spend || caster.castsInnately()) {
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
        if (spell.level() > 0 && spend && !caster.castsInnately()) {
            int level = slotLevel == null ? spell.level() : slotLevel;
            caster.setSlotsUsed(level, caster.slotsUsed(level) + 1);
        }
        if (spell.concentration()) {
            caster.concentrateOn(spell.name());
        }
    }
}
