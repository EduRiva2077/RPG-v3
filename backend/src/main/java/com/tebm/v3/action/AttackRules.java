package com.tebm.v3.action;

import com.tebm.v3.token.ActiveEffect.Edge;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.action.ActionDtos.AttackPreview;
import com.tebm.v3.action.ActionDtos.AttackRoll;
import com.tebm.v3.action.ActionDtos.Cover;
import com.tebm.v3.action.ActionDtos.RollMode;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.CreatureSize;
import com.tebm.v3.token.Stance;
import com.tebm.v3.token.Token;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.tebm.v3.scene.CellSet.SQUARE_M;
import static com.tebm.v3.token.Condition.AMEDRONTADO;
import static com.tebm.v3.token.Condition.ATORDOADO;
import static com.tebm.v3.token.Condition.CAIDO;
import static com.tebm.v3.token.Condition.CEGO;
import static com.tebm.v3.token.Condition.ENVENENADO;
import static com.tebm.v3.token.Condition.IMPEDIDO;
import static com.tebm.v3.token.Condition.INCONSCIENTE;
import static com.tebm.v3.token.Condition.INVISIVEL;
import static com.tebm.v3.token.Condition.PARALISADO;
import static com.tebm.v3.token.Condition.PETRIFICADO;

/** Jogada de ataque: Livro do Jogador, capítulo 9 (PDF p. 194-196) e Apêndice A. */
final class AttackRules {

    private static final double EPSILON = 0.001;
    private static final Pattern DICE = Pattern.compile("(\\d+)d(\\d+)");

    private AttackRules() {
    }

    /** Distância entre espaços: adjacente = 1,5 m. */
    static double distance(Scene scene, Token a, Token b) {
        double half = (a.getSize().spaceM() + b.getSize().spaceM()) / 2;
        double dx = Math.max(0, Math.abs(a.getX() - b.getX()) - half);
        double dy = Math.max(0, Math.abs(a.getY() - b.getY()) - half);
        double gap = scene.isGridEnabled()
                ? Math.ceil(Math.max(dx, dy) / SQUARE_M - EPSILON) * SQUARE_M
                : Math.hypot(dx, dy);
        return Math.round((gap + SQUARE_M) * 10) / 10.0;
    }

    static AttackPreview preview(Scene scene, Token attacker, Token target, List<Token> all, AttackOption option,
                                 Cover cover, RollMode forced, int criticalFrom) {
        Attack attack = option.attack();
        double distance = distance(scene, attacker, target);
        boolean melee = attack.reachM() != null && distance <= attack.reachM() + EPSILON;
        Double longRange = attack.longRangeM() != null ? attack.longRangeM() : attack.rangeM();
        boolean ranged = !melee && attack.rangeM() != null;

        String reason = null;
        String incapacity = incapacity(attacker);
        if (incapacity != null) {
            reason = incapacity;
        } else if (attacker.getId().equals(target.getId())) {
            reason = "Escolha outro alvo";
        } else if (target.isDead()) {
            reason = target.getName() + " já está fora de combate";
        } else if (!melee && (!ranged || distance > longRange + EPSILON)) {
            reason = "Fora de alcance";
        } else if (Sight.blocked(scene, attacker, target)) {
            reason = "Uma parede protege " + target.getName();
        }

        List<String> advantage = new ArrayList<>();
        List<String> disadvantage = new ArrayList<>();
        Set<Condition> mine = attacker.getConditions();
        Set<Condition> theirs = target.getConditions();
        if (ranged && distance > attack.rangeM() + EPSILON) {
            disadvantage.add("alcance longo");
        }
        if (ranged && all.stream().anyMatch(o -> o.isHostileTo(attacker) && o.getHitPoints() > 0
                && incapacity(o) == null && !o.getConditions().contains(CEGO)
                && distance(scene, attacker, o) <= SQUARE_M + EPSILON)) {
            disadvantage.add("inimigo ao lado");
        }
        if (option.heavy() && attacker.getSize().ordinal() < CreatureSize.MEDIUM.ordinal()) {
            disadvantage.add("arma pesada demais para o tamanho");
        }
        if (attacker.getExhaustion() >= 3) {
            disadvantage.add("atacante exausto");
        }
        int bonus = attack.attackBonus();
        int damage = attack.damageBonus();
        List<String> notes = new ArrayList<>();
        if (attacker.divinity() != null && attacker.divinity().battleSense() > 0) {
            bonus += attacker.divinity().battleSense();
            notes.add("Sentidos de Batalha: +" + attacker.divinity().battleSense() + " no ataque");
        }
        for (ActiveEffect e : attacker.getEffects()) {
            if (applies(e, option, melee)) {
                if (e.attacks() != null) {
                    (e.attacks() == Edge.ADVANTAGE ? advantage : disadvantage).add(e.name());
                }
                bonus += e.attackBonus();
                damage += e.damageBonus();
                String change = (e.attackBonus() == 0 ? "" : signed(e.attackBonus()) + " no ataque ")
                        + (e.damageBonus() == 0 ? "" : signed(e.damageBonus()) + " no dano");
                if (!change.isBlank()) {
                    notes.add(e.name() + ": " + change.strip());
                }
            }
        }
        for (ActiveEffect e : target.getEffects()) {
            if (e.attackedBy() != null) {
                (e.attackedBy() == Edge.ADVANTAGE ? advantage : disadvantage).add("alvo sob " + e.name());
            }
        }
        for (Condition c : List.of(AMEDRONTADO, CAIDO, CEGO, ENVENENADO, IMPEDIDO)) {
            if (mine.contains(c)) {
                disadvantage.add("atacante " + c.label().toLowerCase());
            }
        }
        if (mine.contains(INVISIVEL)) {
            advantage.add("atacante invisível");
        }
        for (Condition c : List.of(ATORDOADO, CEGO, IMPEDIDO, INCONSCIENTE, PARALISADO, PETRIFICADO)) {
            if (theirs.contains(c)) {
                advantage.add("alvo " + c.label().toLowerCase());
            }
        }
        boolean helpless = target.getHitPoints() == 0;
        if (helpless && !theirs.contains(INCONSCIENTE)) {
            advantage.add("alvo inconsciente");
        }
        if (helpless || theirs.contains(CAIDO) || theirs.contains(INCONSCIENTE)) { // inconsciente também está caído
            (distance <= SQUARE_M + EPSILON ? advantage : disadvantage).add("alvo caído");
        }
        if (theirs.contains(INVISIVEL)) {
            disadvantage.add("alvo invisível");
        }
        if (dodging(target) && !theirs.contains(CEGO) && !mine.contains(INVISIVEL)) { // só contra quem ele vê
            disadvantage.add("alvo esquivando");
        }

        RollMode mode = forced != null ? forced
                : advantage.isEmpty() == disadvantage.isEmpty() ? RollMode.NORMAL
                : advantage.isEmpty() ? RollMode.DISADVANTAGE : RollMode.ADVANTAGE;
        advantage.forEach(a -> notes.add("Vantagem: " + a));
        disadvantage.forEach(d -> notes.add("Desvantagem: " + d));
        if (autoCritical(target, distance)) {
            notes.add("Acerto é crítico: alvo indefeso a 1,5 m");
        }
        return new AttackPreview(attack.name(), distance, rangeText(attack), reason == null, reason, mode, notes,
                bonus, target.currentArmorClass() + cover.bonus(), attack.dice(), damage, attack.damageType(), criticalFrom, melee);
    }

    /** Efeitos presos à Força só valem corpo a corpo. */
    static boolean applies(ActiveEffect e, AttackOption option, boolean melee) {
        return !e.strengthOnly() || (option.strength() && melee);
    }

    private static String signed(int n) {
        return n > 0 ? "+" + n : String.valueOf(n);
    }

    /** Esquivar se perde incapacitado ou com deslocamento 0 (PDF p. 192). */
    private static boolean dodging(Token t) {
        return t.getStance() == Stance.ESQUIVANDO && incapacity(t) == null && t.currentSpeedM() > 0
                && t.getConditions().stream().noneMatch(Condition::preventsMovement);
    }

    /** Atordoado, inconsciente, paralisado e petrificado falham em Força e Destreza sem rolar (Apêndice A, PDF p. 289-291). */
    static boolean autoFail(Token t, String ability) {
        return ("FOR".equals(ability) || "DES".equals(ability)) && (t.getHitPoints() == 0
                || t.getConditions().stream().anyMatch(c -> c == ATORDOADO || c == INCONSCIENTE || c == PARALISADO || c == PETRIFICADO));
    }

    /** O que muda na resistência do alvo; null quando nada muda. */
    static String saveNote(Token t, String ability, boolean magic) {
        if (ability == null) {
            return null;
        }
        if (autoFail(t, ability)) {
            return "Falha automática";
        }
        List<String> notes = new ArrayList<>();
        if (ability.equals("DES") && t.getConditions().contains(IMPEDIDO)) {
            notes.add("Desvantagem: impedido");
        }
        if (t.getExhaustion() >= 3) {
            notes.add("Desvantagem: exausto");
        }
        if (ability.equals("DES") && dodging(t)) {
            notes.add("Vantagem: esquivando");
        }
        if (magic && t.currentDefenses().magicResistance()) {
            notes.add("Vantagem: resistência à magia");
        }
        return notes.isEmpty() ? null : String.join("; ", notes);
    }

    /** Outro inimigo do alvo, capaz de lutar, a 1,5 m dele. */
    static boolean flanked(Scene scene, Token attacker, Token target, List<Token> all) {
        return all.stream().anyMatch(o -> !o.getId().equals(attacker.getId()) && o.isHostileTo(target)
                && incapacity(o) == null && distance(scene, o, target) <= SQUARE_M + EPSILON);
    }

    static AttackRoll roll(AttackPreview preview, Token attacker, Token target, List<Integer> d20) {
        int natural = attacker.natural(switch (preview.mode()) {
            case NORMAL -> d20.getFirst();
            case ADVANTAGE -> d20.stream().mapToInt(i -> i).max().orElseThrow();
            case DISADVANTAGE -> d20.stream().mapToInt(i -> i).min().orElseThrow();
        });
        int total = natural + preview.bonus();
        boolean hit = natural == 20 || (natural != 1 && total >= preview.targetArmorClass());
        boolean critical = hit && (natural >= preview.criticalFrom() || autoCritical(target, preview.distanceM()));
        return new AttackRoll(natural, total, hit, critical, critical ? doubled(preview.dice()) : preview.dice(),
                preview.damageBonus(), List.of());
    }

    /** Acerto crítico joga os dados de dano duas vezes; o modificador soma uma vez só. */
    static String doubled(String dice) {
        return dice == null ? null : multiplied(dice, 2);
    }

    static String multiplied(String dice, int times) {
        Matcher m = DICE.matcher(dice);
        return m.replaceAll(r -> Integer.parseInt(r.group(1)) * times + "d" + r.group(2));
    }

    static String incapacity(Token token) {
        if (token.getHitPoints() == 0) {
            return token.getName() + " está com 0 PV";
        }
        return token.getConditions().stream().filter(Condition::preventsActions).sorted().findFirst()
                .map(c -> token.getName() + " está " + c.label().toLowerCase()).orElse(null);
    }

    private static boolean autoCritical(Token target, double distance) {
        return distance <= SQUARE_M + EPSILON && (target.getHitPoints() == 0
                || target.getConditions().contains(PARALISADO) || target.getConditions().contains(INCONSCIENTE));
    }

    private static String rangeText(Attack a) {
        String reach = a.reachM() == null ? "" : metres(a.reachM()) + " m";
        String range = a.rangeM() == null ? "" : metres(a.rangeM())
                + (a.longRangeM() == null || a.longRangeM().equals(a.rangeM()) ? "" : "/" + metres(a.longRangeM())) + " m";
        return reach.isEmpty() ? range : range.isEmpty() ? reach : reach + " ou " + range;
    }

    static String metres(double value) {
        return (value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value)).replace('.', ',');
    }
}
