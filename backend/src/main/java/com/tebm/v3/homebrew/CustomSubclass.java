package com.tebm.v3.homebrew;

import com.tebm.v3.character.Proficiency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;

/** Subclasse criada pelo Mestre. ofClass é o rótulo da classe, do livro ou da forja. */
public record CustomSubclass(
        String id, @NotBlank @Size(max = 80) String name, @NotBlank @Size(max = 80) String ofClass,
        Set<@NotNull Proficiency> proficiencies, @Size(max = 40) List<@NotNull @Valid CustomFeature> features,
        @Size(max = 4000) String description
) {
    public CustomSubclass {
        name = name == null ? null : name.trim();
        proficiencies = proficiencies == null ? Set.of() : Set.copyOf(proficiencies);
        features = features == null ? List.of() : List.copyOf(features);
    }
}
