package com.tebm.v3.character;

import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.CreatureSize;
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
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * O que o jogador escreve na ficha. Valores derivados (CA, bônus, CD) são calculados em CharacterRules e nunca
 * guardados aqui. weapons, spells e attacks são ids do compêndio ou da forja da campanha.
 */
public record CharacterSheet(
        @NotBlank @Size(max = 80) String name,
        @Size(max = 80) String playerName,
        Race race,
        @Size(max = 80) String background,
        @Size(max = 40) String alignment,
        CharacterClass characterClass,
        @Size(max = 80) String subclass,
        CreatureSize size,
        @NotBlank @Size(max = 20) String icon,
        UUID imageAssetId,
        @NotNull @Valid AbilityScores abilities,
        @Min(1) @Max(999) int maxHitPoints,
        /* deslocamento da raça, antes dos bônus de classe */ @DecimalMin("0") @DecimalMax("60") double speedM,
        Armor armor,
        boolean shield,
        @Min(-5) @Max(20) int armorClassBonus,
        /* CA fixa informada pelo Mestre; null calcula */ @Min(1) @Max(50) Integer armorClassOverride,
        FightingStyle fightingStyle,
        /* para Ataque Extra que vem de subclasse; null usa a classe */ @Min(1) @Max(6) Integer attacksPerAction,
        @Size(max = 30) List<@NotNull String> weapons,
        @Size(max = 120) List<@NotNull String> spells,
        @Size(max = 30) List<@NotNull String> attacks,
        Set<@NotNull Skill> skills,
        Set<@NotNull Skill> expertise,
        Set<@NotNull Proficiency> extraProficiencies,
        @Size(max = 40) Set<@NotNull String> extraWeapons,
        /* libera magias fora da lista da classe: domínio, raça, talento */ boolean anySpell,
        @Size(max = 12) Map<@NotNull @Size(max = 30) String, @Size(max = 4000) String> story,
        @Size(max = 4000) String notes
) {
    public CharacterSheet {
        name = name == null ? null : name.trim();
        race = race == null ? Race.OUTRA : race;
        size = size == null ? race.size() : size;
        armor = armor == null ? Armor.NENHUMA : armor;
        weapons = weapons == null ? List.of() : weapons.stream().distinct().toList();
        spells = spells == null ? List.of() : spells.stream().distinct().toList();
        attacks = attacks == null ? List.of() : attacks.stream().distinct().toList();
        skills = skills == null ? Set.of() : Set.copyOf(skills);
        expertise = expertise == null ? Set.of() : Set.copyOf(expertise);
        extraProficiencies = extraProficiencies == null ? Set.of() : Set.copyOf(extraProficiencies);
        extraWeapons = extraWeapons == null ? Set.of() : Set.copyOf(extraWeapons);
        story = story == null ? Map.of() : story.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    CharacterSheet leveled(AbilityScores abilities, int maxHitPoints) {
        return new CharacterSheet(name, playerName, race, background, alignment, characterClass, subclass, size, icon,
                imageAssetId, abilities, maxHitPoints, speedM, armor, shield, armorClassBonus, armorClassOverride,
                fightingStyle, attacksPerAction, weapons, spells, attacks, skills, expertise, extraProficiencies,
                extraWeapons, anySpell, story, notes);
    }
}
