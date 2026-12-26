package com.tebm.v3.scene;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Como a câmera da tela dos jogadores se comporta. FIXED usa o ângulo que o Mestre mandou: x e y são o ponto olhado, em
 * metros, e azimuth e tilt vêm em radianos.
 */
public record PlayerView(@NotNull Mode mode, @DecimalMin("0") @DecimalMax("300") double x, @DecimalMin("0") @DecimalMax("300") double y,
                         @DecimalMin("0") @DecimalMax("2000") double distance, @DecimalMin("-1000") @DecimalMax("1000") double azimuth,
                         @DecimalMin("0") @DecimalMax("1.6") double tilt) {

    public enum Mode { AUTO, MAP, TURN, FIXED }

    static final PlayerView DEFAULT = new PlayerView(Mode.AUTO, 0, 0, 0, 0, 0);
}
