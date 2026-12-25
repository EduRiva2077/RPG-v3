package com.tebm.v3.token;

import java.util.List;

/** Espaços e habilidade de conjuração já resolvidos pela ficha (subclasses e multiclasse). */
public record CastingSheet(List<Integer> slots, String ability, int pactLevel, int pactSlots,
                           /* de criaturas, para o dano dos truques; 0 usa o nível do token */ int level) {
}
