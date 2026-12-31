package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.PowerPreview;
import com.tebm.v3.action.ActionDtos.PowerRequest;
import com.tebm.v3.action.ActionDtos.PowerTarget;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.cue.Cue;
import com.tebm.v3.cue.Cues;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.divine.DivinePowers;
import com.tebm.v3.power.Power;
import com.tebm.v3.power.Power.Amount;
import com.tebm.v3.power.Power.Targets;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TokenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Usa um poder: cobra a economia do turno e a reserva e aplica o que ele faz nos alvos. */
@Service
public class PowerService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final Attacks attacks;
    private final Powers powers;
    private final ChronicleService chronicle;

    private final Cues cues;

    PowerService(SceneRepository scenes, TokenRepository tokens, Attacks attacks, Powers powers, ChronicleService chronicle, Cues cues) {
        this.cues = cues;
        this.scenes = scenes;
        this.tokens = tokens;
        this.attacks = attacks;
        this.powers = powers;
        this.chronicle = chronicle;
    }

    /** null quando o poder pode ser usado agora. */
    static String refusal(Token token, Power p, int cost, TurnBudget budget) {
        String incapacity = AttackRules.incapacity(token);
        if (incapacity != null) {
            return incapacity;
        }
        if (p.pool() != null && token.resourceUsed(p.pool().id()) + cost > p.pool().max()) {
            return p.pool().max() - token.resourceUsed(p.pool().id()) < 1
                    ? p.pool().label() + ": " + switch (p.pool().recovery()) {
                        case SHORT -> "sem usos até o descanso curto";
                        case LONG -> "sem usos até o descanso longo";
                        case TURN -> "sem usos até o próximo turno";
                        case RECHARGE -> "ainda não recarregou";
                    }
                    : p.pool().label() + ": restam " + (p.pool().max() - token.resourceUsed(p.pool().id()));
        }
        return budget.refusal(p.economy());
    }

    @Transactional(readOnly = true)
    public PowerPreview preview(UUID sceneId, UUID tokenId, PowerRequest r) {
        Scene scene = scenes.require(sceneId);
        Token user = tokens.require(sceneId, tokenId);
        PlayerCharacter character = attacks.characterOf(user);
        Power p = power(user, character, r.powerId());
        String reason = refusal(user, p, cost(p, r), new TurnBudget(scene, user, character));
        List<PowerTarget> targets = targets(scene, user, p, r).stream().map(t -> target(scene, user, p, t)).toList();
        if (reason == null) {
            reason = targets.stream().map(PowerTarget::problem).filter(x -> x != null).findFirst()
                    .orElse(targets.isEmpty() ? "Escolha o alvo" : null);
        }
        Integer budget = p.amount() != Amount.BUDGET ? null : p.budget() != null ? p.budget()
                : Integer.valueOf(p.pool().max() - user.resourceUsed(p.pool().id()));
        return new PowerPreview(p, reason, budget, targets);
    }

    @Transactional
    public void use(UUID sceneId, UUID tokenId, PowerRequest r) {
        Scene scene = scenes.require(sceneId);
        Token user = tokens.require(sceneId, tokenId);
        PlayerCharacter character = attacks.characterOf(user);
        Power p = power(user, character, r.powerId());
        PowerPreview preview = preview(sceneId, tokenId, r);
        if (preview.blocked() != null) {
            throw new RuleViolationException(preview.blocked() + ".");
        }
        List<Token> targets = targets(scene, user, p, r);
        Map<UUID, Integer> amounts = r.amounts() == null ? Map.of() : r.amounts();
        Map<UUID, Integer> saves = r.saves() == null ? Map.of() : r.saves();
        int shared = targets.stream().mapToInt(t -> amounts.getOrDefault(t.getId(), 0)).sum();
        if (preview.budget() != null && (shared < 1 || shared > preview.budget())) {
            throw new RuleViolationException("Reparta de 1 a " + preview.budget() + " PV entre os alvos.");
        }
        if (p.dice() != null && r.amount() == null) {
            throw new RuleViolationException("Informe a soma de " + p.dice() + ".");
        }
        int rolled = (r.amount() == null ? 0 : r.amount()) + p.bonus();

        StringBuilder text = new StringBuilder(user.getName() + " usou " + p.name() + ".");
        List<Token> touched = new ArrayList<>(List.of(user));
        List<Runnable> effects = new ArrayList<>();
        List<Cue.Target> struck = new ArrayList<>();
        for (Token t : targets) {
            if (!touched.contains(t)) {
                touched.add(t);
            }
            boolean saved = false;
            if (p.saveAbility() != null) {
                Integer d20 = saves.get(t.getId());
                boolean lost = AttackRules.autoFail(t, p.saveAbility());
                if (d20 == null && !lost) {
                    throw new RuleViolationException("Informe a resistência de " + t.getName() + ".");
                }
                saved = !lost && t.natural(d20) + t.saveBonus(p.saveAbility()) >= p.saveDc();
                text.append(' ').append(t.getName()).append(saved ? " resistiu." : " falhou na resistência.");
            }
            struck.add(new Cue.Target(t.getId(), saved ? Cue.Outcome.SAVED : p.amount() == Amount.DAMAGE || p.amount() == Amount.FELL ? Cue.Outcome.HIT
                    : p.amount() == Amount.NONE ? Cue.Outcome.AFFECTED : Cue.Outcome.HEALED));
            apply(p, t, saved, p.amount() == Amount.BUDGET ? amounts.getOrDefault(t.getId(), 0) : rolled, text, effects);
        }
        chronicle.record(scene, text.toString(), touched.toArray(Token[]::new));
        if (p.pool() != null) {
            int spent = p.amount() == Amount.BUDGET && p.budget() == null ? shared : cost(p, r);
            user.setResourceUsed(p.pool().id(), user.resourceUsed(p.pool().id()) + spent);
        }
        new TurnBudget(scene, user, character).spend(p.economy());
        if (p.extraAction()) {
            user.setTurnUse(DivinePowers.isAction(p) ? user.getTurnUse().granting(true) : user.getTurnUse().withAction(null));
        }
        effects.forEach(Runnable::run);
        boolean healing = p.amount() != Amount.DAMAGE && p.amount() != Amount.NONE && p.amount() != Amount.FELL;
        cues.play(sceneId, Cue.of(Cue.Kind.POWER, user.getId(), p.damageType(), healing, null, struck));
    }

    private static void apply(Power p, Token t, boolean saved, int amount, StringBuilder text, List<Runnable> effects) {
        switch (p.amount()) {
            case HEAL, BUDGET -> {
                if (amount > 0) {
                    text.append(' ').append(t.getName()).append(" recuperou ")
                            .append(Math.min(amount, t.getMaxHitPoints() - t.getHitPoints())).append(" PV.");
                    effects.add(() -> t.heal(amount));
                }
            }
            case TEMPORARY -> {
                text.append(' ').append(t.getName()).append(" recebeu ").append(amount).append(" PV temporários.");
                effects.add(() -> t.gainTemporaryHitPoints(amount));
            }
            case DAMAGE -> {
                Double factor = t.currentDefenses().factor(p.damageType(), true);
                int base = !saved ? amount : p.halfOnSave() ? amount / 2 : 0;
                int damage = (int) (base * (factor == null ? 1 : factor));
                if (base > 0) {
                    text.append(' ').append(TokenService.damageMessage(t, damage, false))
                            .append(TokenService.defenseMessage(factor, p.damageType()));
                    effects.add(() -> t.damage(damage, false));
                }
            }
            case FELL -> {
                if (!saved) {
                    text.append(' ').append(t.getName()).append(" caiu a 0 PV.");
                    effects.add(() -> t.damage(t.getHitPoints() + t.getTemporaryHitPoints(), false));
                }
            }
            case NONE -> {
            }
        }
        if (saved) {
            return;
        }
        Condition c = p.condition();
        if (c != null) {
            if (t.currentDefenses().conditions().contains(c.name())) {
                text.append(' ').append(t.getName()).append(" é imune a ").append(c.label().toLowerCase()).append('.');
            } else {
                text.append(' ').append(t.getName()).append(" está ").append(c.label().toLowerCase()).append('.');
                effects.add(() -> {
                    Set<Condition> next = new HashSet<>(t.getConditions());
                    next.add(c);
                    t.setConditions(next);
                    if (c.preventsActions()) {
                        t.stopConcentrating();
                    }
                });
            }
        }
        if (p.effect() != null) {
            effects.add(() -> t.addEffect(p.effect()));
        }
    }

    private static int cost(Power p, PowerRequest r) {
        return p.amount() == Amount.BUDGET && p.budget() == null ? 1
                : p.variableCost() && r.cost() != null ? r.cost() : p.cost();
    }

    private Power power(Token user, PlayerCharacter character, String id) {
        return powers.of(user, character).stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException("Quem age não tem esse poder."));
    }

    private List<Token> targets(Scene scene, Token user, Power p, PowerRequest r) {
        if (p.targets() == Targets.SELF) {
            return List.of(user);
        }
        Set<UUID> chosen = r.targetIds() == null ? Set.of() : new HashSet<>(r.targetIds());
        List<Token> found = tokens.findBySceneIdOrderByCreatedAt(scene.getId()).stream()
                .filter(t -> chosen.contains(t.getId())).toList();
        return p.targets() == Targets.ONE && found.size() > 1 ? found.subList(0, 1) : found;
    }

    private static PowerTarget target(Scene scene, Token user, Power p, Token t) {
        double distance = t.getId().equals(user.getId()) ? 0 : AttackRules.distance(scene, user, t);
        String problem = p.rangeM() != null && distance > p.rangeM() + 0.01 ? t.getName() + " está fora de alcance"
                : t.isDead() ? t.getName() + " já está fora de combate"
                : spared(user, p, t) ? t.getName() + " é imune: tem Posto Divino igual ou maior" : null;
        return new PowerTarget(t.getId(), t.getName(), p.saveAbility() == null ? null : t.saveBonus(p.saveAbility()),
                AttackRules.autoFail(t, p.saveAbility()), AttackRules.saveNote(t, p.saveAbility(), !DivinePowers.isDivine(p)), problem);
    }

    private static boolean spared(Token user, Power p, Token t) {
        return p.saveAbility() != null && DivinePowers.isDivine(p) && t.divinity() != null && user.divinity() != null
                && t.divinity().rank() >= user.divinity().rank();
    }
}
