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
    /** Modificador de habilidade: (valor - 10) / 2, arredondado para baixo. */
    public static int modifier(int score) {
        return Math.floorDiv(score - 10, 2);
    }
}
