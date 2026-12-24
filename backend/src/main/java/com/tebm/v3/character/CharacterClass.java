package com.tebm.v3.character;

import java.util.List;

/** Classes do Livro do Jogador, capítulo 3: dado de vida, resistências e conjuração. */
public enum CharacterClass {
    BARBARO("Bárbaro", 12, List.of("FOR", "CON"), null, Casting.NONE),
    BARDO("Bardo", 8, List.of("DES", "CAR"), "CAR", Casting.FULL),
    BRUXO("Bruxo", 8, List.of("SAB", "CAR"), "CAR", Casting.PACT),
    CLERIGO("Clérigo", 8, List.of("SAB", "CAR"), "SAB", Casting.FULL),
    DRUIDA("Druida", 8, List.of("INT", "SAB"), "SAB", Casting.FULL),
    FEITICEIRO("Feiticeiro", 6, List.of("CON", "CAR"), "CAR", Casting.FULL),
    GUERREIRO("Guerreiro", 10, List.of("FOR", "CON"), null, Casting.NONE),
    LADINO("Ladino", 8, List.of("DES", "INT"), null, Casting.NONE),
    MAGO("Mago", 6, List.of("INT", "SAB"), "INT", Casting.FULL),
    MONGE("Monge", 8, List.of("FOR", "DES"), null, Casting.NONE),
    PALADINO("Paladino", 10, List.of("SAB", "CAR"), "CAR", Casting.HALF),
    PATRULHEIRO("Patrulheiro", 10, List.of("FOR", "DES"), "SAB", Casting.HALF);

    enum Casting { NONE, FULL, HALF, PACT }

    /** Espaços por nível de conjurador; a posição 0 é o 1º nível de magia. */
    private static final int[][] FULL_SLOTS = {
            {2}, {3}, {4, 2}, {4, 3}, {4, 3, 2}, {4, 3, 3}, {4, 3, 3, 1}, {4, 3, 3, 2}, {4, 3, 3, 3, 1},
            {4, 3, 3, 3, 2}, {4, 3, 3, 3, 2, 1}, {4, 3, 3, 3, 2, 1}, {4, 3, 3, 3, 2, 1, 1}, {4, 3, 3, 3, 2, 1, 1},
            {4, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 2, 1, 1, 1, 1},
            {4, 3, 3, 3, 3, 1, 1, 1, 1}, {4, 3, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 3, 2, 2, 1, 1}};

    private final String label;
    private final int hitDie;
    private final List<String> saves;
    private final String spellAbility;
    private final Casting casting;

    CharacterClass(String label, int hitDie, List<String> saves, String spellAbility, Casting casting) {
        this.label = label;
        this.hitDie = hitDie;
        this.saves = saves;
        this.spellAbility = spellAbility;
        this.casting = casting;
    }

    /** Quantidade de espaços de magia para cada nível de magia (1 a 9). */
    public int[] slots(int level) {
        int[] slots = new int[9];
        if (level < 1) {
            return slots;
        }
        switch (casting) {
            case FULL -> System.arraycopy(FULL_SLOTS[level - 1], 0, slots, 0, FULL_SLOTS[level - 1].length);
            case HALF -> {
                if (level >= 2) {
                    int[] row = FULL_SLOTS[(level + 1) / 2 - 1];
                    System.arraycopy(row, 0, slots, 0, row.length);
                }
            }
            case PACT -> slots[Math.min(5, (level + 1) / 2) - 1] = level == 1 ? 1 : level < 11 ? 2 : level < 17 ? 3 : 4;
            default -> {
            }
        }
        return slots;
    }

    public static int proficiencyBonus(int level) {
        return 2 + (Math.max(1, level) - 1) / 4;
    }

    public String label() {
        return label;
    }

    public int hitDie() {
        return hitDie;
    }

    public List<String> saves() {
        return saves;
    }

    public String spellAbility() {
        return spellAbility;
    }
}
