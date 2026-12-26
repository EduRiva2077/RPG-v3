package com.tebm.v3.scene;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cartão que o Mestre põe na tela dos jogadores: um item achado, uma carta, um aviso. */
public record Handout(@NotBlank @Size(max = 120) String title, @Size(max = 120) String subtitle, @Size(max = 6000) String text) {
}
