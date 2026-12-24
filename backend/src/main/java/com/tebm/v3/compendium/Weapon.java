package com.tebm.v3.compendium;

/** Arma da tabela do capítulo 5. */
public record Weapon(String id, String name, String category, String price, String dice, String damageType,
                     String weight, String properties, boolean ranged, boolean finesse, String versatileDice,
                     Double reachM, Double rangeM, Double longRangeM) {
}
