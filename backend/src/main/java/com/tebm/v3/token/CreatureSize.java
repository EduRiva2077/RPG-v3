package com.tebm.v3.token;

/** Espaço ocupado por categoria de tamanho (docs/rules/engine/02-movimento-e-distancia.md). */
public enum CreatureSize {
    TINY(0.75), SMALL(1.5), MEDIUM(1.5), LARGE(3), HUGE(4.5), GARGANTUAN(6);

    private final double spaceM;

    CreatureSize(double spaceM) {
        this.spaceM = spaceM;
    }

    public double spaceM() {
        return spaceM;
    }
}
