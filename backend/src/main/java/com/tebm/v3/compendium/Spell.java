package com.tebm.v3.compendium;

import java.util.List;

/**
 * Magia do Livro do Jogador, capítulo 11. Os campos mecânicos são lidos do texto; quando o texto não
 * traz um valor direto, o campo fica nulo e o Mestre decide pela descrição.
 */
public record Spell(
        String id, String name, int level, String school, boolean ritual, String castingTime, String range,
        Double rangeM, String components, String duration, boolean concentration, List<String> classes,
        Shape shape, Double sizeM, String saveAbility, boolean halfOnSave, boolean attackRoll,
        String dice, boolean healing, boolean addsAbilityModifier, int flatBonus, String damageType,
        String scalingDice, String description, int page
) {
    public enum Shape { SPHERE, CONE, CUBE, LINE, CYLINDER }

    /** Área que sai do próprio conjurador (cone, linha, aura). */
    public boolean fromCaster() {
        return shape != null && rangeM != null && rangeM == 0;
    }
}
