package com.tebm.v3.item;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Peças de cobre, prata, electro, ouro e platina. */
public record Coins(@Min(0) @Max(9_999_999) int copper, @Min(0) @Max(9_999_999) int silver, @Min(0) @Max(9_999_999) int electrum,
                    @Min(0) @Max(9_999_999) int gold, @Min(0) @Max(9_999_999) int platinum) {

    public static final Coins NONE = new Coins(0, 0, 0, 0, 0);

    /** 50 moedas pesam meio quilo. */
    double weightKg() {
        return ((long) copper + silver + electrum + gold + platinum) * 0.01;
    }
}
