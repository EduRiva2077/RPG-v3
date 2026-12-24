package com.tebm.v3.homebrew;

import com.tebm.v3.action.Economy;

import java.util.List;

/**
 * Ataque criado pelo Mestre. ability é a habilidade somada ao acerto (FOR..CAR) ou null para bônus fixo.
 * classes (rótulos) e minLevel limitam quem pode usar.
 */
public record CustomAttack(
        String id, String name, String ability, boolean proficient, int attackBonus, String dice,
        boolean addsAbilityToDamage, int damageBonus, String damageType, Double reachM, Double rangeM, Double longRangeM,
        Economy economy, List<String> classes, int minLevel, String description
) {
}
