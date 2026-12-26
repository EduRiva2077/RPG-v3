package com.tebm.v3.homebrew;

import com.tebm.v3.character.ClassTraits;
import com.tebm.v3.character.Proficiency;
import com.tebm.v3.token.AbilityScores;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Classe criada pelo Mestre, com as mesmas peças das do livro. extraAttacks são os níveis em que ganha mais um ataque;
 * primary são as habilidades que exigem 13 na multiclasse.
 */
public record CustomClass(
        String id, @NotBlank @Size(max = 80) String name, int hitDie,
        @NotNull @Size(min = 2, max = 2) List<@NotNull @Pattern(regexp = "FOR|DES|CON|INT|SAB|CAR") String> saves,
        @NotEmpty @Size(max = 2) List<@NotNull @Pattern(regexp = "FOR|DES|CON|INT|SAB|CAR") String> primary,
        @NotNull Casting casting, @Pattern(regexp = "INT|SAB|CAR") String spellAbility,
        /* classe do livro cuja lista usa; null = só as magias marcadas para ela na forja */ @Size(max = 80) String spellList,
        boolean prepares, Set<@NotNull Proficiency> proficiencies, @Size(max = 12) Set<@NotNull String> weapons,
        @Min(2) @Max(4) int skillChoices, @Size(max = 3) List<@NotNull @Min(2) @Max(20) Integer> extraAttacks,
        @Size(max = 60) List<@NotNull @Valid CustomFeature> features, @Size(max = 4000) String description
) implements ClassTraits {

    private static final Set<Integer> INCREASES = Set.of(4, 8, 12, 16, 19);

    public CustomClass {
        name = name == null ? null : name.trim();
        proficiencies = proficiencies == null ? Set.of() : Set.copyOf(proficiencies);
        weapons = weapons == null ? Set.of() : Set.copyOf(weapons);
        extraAttacks = extraAttacks == null ? List.of() : extraAttacks.stream().distinct().sorted().toList();
        features = features == null ? List.of() : List.copyOf(features);
        spellAbility = casting == Casting.NONE ? null : spellAbility;
        spellList = casting == Casting.NONE ? null : spellList;
    }

    @Override
    public String label() {
        return name;
    }

    /** Como no livro, a armadura pesada só vem para quem começa na classe. */
    @Override
    public Set<Proficiency> multiclassProficiencies() {
        return proficiencies.stream().filter(p -> p != Proficiency.ARMADURA_PESADA).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public int attacksPerAction(int level) {
        return 1 + (int) extraAttacks.stream().filter(l -> level >= l).count();
    }

    @Override
    public boolean increasesAbilityAt(int level) {
        return INCREASES.contains(level);
    }

    @Override
    public String multiclassRefusal(AbilityScores a) {
        return primary.stream().allMatch(code -> a.score(code) >= 13) ? null
                : "Multiclasse com " + name + " exige 13 em " + String.join(" e ", primary);
    }
}
