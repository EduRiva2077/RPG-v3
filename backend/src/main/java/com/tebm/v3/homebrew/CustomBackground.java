package com.tebm.v3.homebrew;

import com.tebm.v3.character.Skill;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/** Antecedente criado pelo Mestre: duas perícias, idiomas ou ferramentas e uma característica. */
public record CustomBackground(
        String id, @NotBlank @Size(max = 80) String name, @NotNull @Size(min = 2, max = 2) Set<@NotNull Skill> skills,
        @Size(max = 300) String tools, @Size(max = 80) String feature, @Size(max = 2000) String description
) {
    public CustomBackground {
        name = name == null ? null : name.trim();
    }
}
