package com.tebm.v3.token;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Ataque pronto para usar. reachM vale para corpo a corpo e rangeM/longRangeM para distância;
 * armas de arremesso têm os dois.
 */
public record Attack(
        @NotBlank @Size(max = 80) String name,
        Double reachM,
        Double rangeM,
        Double longRangeM,
        int attackBonus,
        @Pattern(regexp = "\\d{1,2}d\\d{1,3}(?: \\+ \\d{1,2}d\\d{1,3})*") String dice,
        int damageBonus,
        @Size(max = 80) String damageType
) {
}
