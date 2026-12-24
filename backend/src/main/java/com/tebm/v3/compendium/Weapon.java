package com.tebm.v3.compendium;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

/**
 * Arma da tabela do capítulo 5 ou criada pelo Mestre. As criadas podem ter bônus mágico, dado extra e uma lista
 * de classes (rótulos): quando existe, só essas classes usam a arma.
 */
public record Weapon(String id, String name, String category, String price, String dice, String damageType,
                     String weight, String properties, boolean ranged, boolean finesse, String versatileDice,
                     Double reachM, Double rangeM, Double longRangeM,
                     boolean light, boolean heavy, boolean twoHanded, boolean loading, int magicBonus, String extraDice,
                     List<String> classes) {

    @JsonIgnore
    public boolean isSimple() {
        return category.startsWith("Armas Simples");
    }
}
