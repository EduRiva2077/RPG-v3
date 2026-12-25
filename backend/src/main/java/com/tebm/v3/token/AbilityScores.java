package com.tebm.v3.token;

import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Embeddable
public record AbilityScores(
        @Min(1) @Max(30) int strength,
        @Min(1) @Max(30) int dexterity,
        @Min(1) @Max(30) int constitution,
        @Min(1) @Max(30) int intelligence,
        @Min(1) @Max(30) int wisdom,
        @Min(1) @Max(30) int charisma
) {
    public int score(String code) {
        return switch (code) {
            case "FOR" -> strength;
            case "DES" -> dexterity;
            case "CON" -> constitution;
            case "INT" -> intelligence;
            case "SAB" -> wisdom;
            case "CAR" -> charisma;
            default -> throw new IllegalArgumentException("Habilidade desconhecida: " + code);
        };
    }

    public AbilityScores atLeast(int minimum) {
        return new AbilityScores(Math.max(minimum, strength), Math.max(minimum, dexterity), Math.max(minimum, constitution),
                Math.max(minimum, intelligence), Math.max(minimum, wisdom), Math.max(minimum, charisma));
    }

    public int modifier(String code) {
        return modifier(score(code));
    }

    /** Modificador de habilidade: (valor - 10) / 2, arredondado para baixo. */
    public static int modifier(int score) {
        return Math.floorDiv(score - 10, 2);
    }
}
