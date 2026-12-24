package com.tebm.v3.character;

/** Tabela Avanço de Personagem, capítulo 1. */
public final class Experience {

    public static final int MAX_LEVEL = 20;
    private static final int[] THRESHOLDS = {0, 300, 900, 2_700, 6_500, 14_000, 23_000, 34_000, 48_000, 64_000, 85_000,
            100_000, 120_000, 140_000, 165_000, 195_000, 225_000, 265_000, 305_000, 355_000};

    private Experience() {
    }

    /** XP mínimo para estar no nível (1 a 20). */
    public static int threshold(int level) {
        return THRESHOLDS[level - 1];
    }

    public static boolean canLevelUp(int level, int experience) {
        return level < MAX_LEVEL && experience >= threshold(level + 1);
    }
}
