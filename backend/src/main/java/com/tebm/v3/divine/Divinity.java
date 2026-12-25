package com.tebm.v3.divine;

import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Defenses;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * O que o Posto Divino muda nos números de quem o tem (Deuses e Divindades, capítulos Características Divinas e
 * Talentos Divinos). Regra da casa: só vale nas campanhas que a ligam.
 */
public record Divinity(int rank, Set<String> talents, String damageType) {

    public static final int MIN_ABILITY = 17;
    /** Fileiras 0, 1–5, 6–10, 11–15 e 16–20. */
    private static final double[] SPEED = {3, 6, 9, 12, 18};
    private static final int[] ABILITY_POINTS = {8, 10, 14, 15, 16, 17, 20, 22, 24, 26, 28};

    /** null para mortais. */
    public static Divinity of(DivineSheet sheet) {
        return sheet == null ? null : new Divinity(sheet.rank(), Set.copyOf(sheet.talents()),
                sheet.damageType() == null || sheet.damageType().isBlank() ? "radiante" : sheet.damageType());
    }

    private int row() {
        return (rank + 4) / 5;
    }

    public boolean has(String talent) {
        return talents.contains(talent);
    }

    public String title() {
        return rank == 0 ? "Semidivindade" : rank < 10 ? "Divindade menor" : rank < 16 ? "Divindade intermediária" : "Divindade maior";
    }

    public int half() {
        return rank / 2;
    }

    public int proficiency() {
        return row() + 1;
    }

    public double speedM() {
        return SPEED[row()];
    }

    /** Em resistências sem proficiência. */
    public int saveBonus() {
        return Math.max(1, half());
    }

    /** proficiency já com o bônus divino. */
    public int armorClass(AbilityScores abilities, int proficiency) {
        return 10 + saveBonus() + proficiency + abilities.modifier("CAR");
    }

    /** PV além dos dados de vida cheios e do talento Robusto. */
    public int hitPoints(AbilityScores abilities) {
        return Math.max(0, abilities.modifier("CON")) * Math.max(1, rank);
    }

    public int regeneration(AbilityScores abilities) {
        return Math.max(0, rank + abilities.modifier("CAR")) * (has("transcender-o-bem") ? 2 : 1);
    }

    /** Sentidos de Batalha: ataque, iniciativa, Percepção e Intuição. */
    public int battleSense() {
        return has("sentidos-de-batalha") ? rank : 0;
    }

    /** Chances sem Esforço: d20 abaixo de 10 vale 10 e todo dano é o máximo. */
    public boolean effortless() {
        return rank >= 16;
    }

    public int actions() {
        return rank == 0 ? 0 : rank < 6 ? 3 : rank < 10 ? 6 : rank < 16 ? 9 : 12;
    }

    public int auraDc(AbilityScores abilities, int proficiency) {
        return 8 + half() + proficiency / 2 + abilities.modifier("CAR");
    }

    public double auraRadiusM() {
        return rank * (rank < 10 ? 3.0 : rank < 16 ? 30 : 1500);
    }

    public int talentLimit() {
        return rank == 0 ? 1 : half() + row() + 1;
    }

    public int abilityPoints() {
        return rank == 20 ? 40 : rank >= 16 ? 36 : rank >= 11 ? 30 : ABILITY_POINTS[rank];
    }

    /** Magias de concentração além da primeira; null é sem limite. */
    public Integer extraConcentrations() {
        return rank == 20 ? null : Integer.valueOf(rank == 0 ? 0 : rank < 6 ? 1 : rank < 10 ? 2 : rank < 16 ? 3 : 4);
    }

    public Defenses defenses(Defenses own) {
        Set<String> conditions = new LinkedHashSet<>(own.conditions());
        conditions.addAll(Set.of("AMEDRONTADO", "ENFEITICADO", "ENVENENADO"));
        Set<String> immune = new LinkedHashSet<>(own.immune());
        immune.add("veneno");
        if (rank > 0) {
            conditions.add(Defenses.EXHAUSTION);
            return new Defenses(own.resist(), immune, own.vulnerable(), own.onlyNonMagical(), true, conditions, true);
        }
        Set<String> resist = new LinkedHashSet<>(own.resist());
        boolean physical = Defenses.PHYSICAL.stream().anyMatch(t -> own.resist().contains(t) || own.immune().contains(t));
        resist.addAll(Defenses.PHYSICAL);
        resist.add("radiante");
        return new Defenses(resist, immune, own.vulnerable(), !physical || own.onlyNonMagical(), true, conditions, false);
    }
}
