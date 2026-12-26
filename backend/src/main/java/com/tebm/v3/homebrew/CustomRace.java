package com.tebm.v3.homebrew;

import com.tebm.v3.character.Proficiency;
import com.tebm.v3.token.CreatureSize;
import com.tebm.v3.token.Defenses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Raça criada pelo Mestre. increases são os aumentos de habilidade que o jogador já soma aos valores da ficha. */
public record CustomRace(
        String id, @NotBlank @Size(max = 80) String name, @NotNull CreatureSize size,
        @DecimalMin("1.5") @DecimalMax("18") double speedM,
        @NotNull Map<@NotNull String, @NotNull @Min(1) @Max(2) Integer> increases,
        Set<@NotNull Proficiency> proficiencies, @Size(max = 12) Set<@NotNull String> weapons, Defenses defenses,
        /* PV a mais por nível, como o anão da colina */ @Min(0) @Max(1) int hitPointsPerLevel,
        @Size(max = 20) List<@NotNull @Valid CustomFeature> features, @Size(max = 4000) String description
) {
    public CustomRace {
        name = name == null ? null : name.trim();
        proficiencies = proficiencies == null ? Set.of() : Set.copyOf(proficiencies);
        weapons = weapons == null ? Set.of() : Set.copyOf(weapons);
        defenses = defenses == null ? Defenses.NONE : defenses;
        features = features == null ? List.of() : List.copyOf(features);
        increases = increases == null ? Map.of() : Map.copyOf(increases);
    }
}
