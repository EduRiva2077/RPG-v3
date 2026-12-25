package com.tebm.v3.divine;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * O que o Mestre escreve sobre um ser divino; null na ficha é um mortal.
 *
 * @param talents    ids de DivineTalent
 * @param damageType dano do portfólio, para o Poderio Divino; null usa radiante
 */
public record DivineSheet(@Min(0) @Max(20) int rank, @Size(max = 30) List<@NotNull String> talents,
                          @Size(max = 30) String damageType) {
    public DivineSheet {
        talents = talents == null ? List.of() : talents.stream().distinct().toList();
    }
}
