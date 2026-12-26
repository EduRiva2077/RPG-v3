package com.tebm.v3.character;

import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.CustomFeature;
import com.tebm.v3.homebrew.CustomSubclass;
import com.tebm.v3.homebrew.Forged;
import com.tebm.v3.item.Coins;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.ItemArmor;
import com.tebm.v3.token.AbilityScores;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
        @Size(max = 4000) String notes,
        /* níveis fora da classe principal; o resto do nível do personagem é dela */
        @Size(max = 5) List<@NotNull @Valid ClassLevel> otherClasses,
        /* poderes da forja */ @Size(max = 30) List<@NotNull String> powers,
        /* de raça, itens e talentos; as de classe entram pelos poderes */ Defenses defenses,
        /* null = mortal */ @Valid DivineSheet divine,
        /* raça e classe da forja, com race OUTRA e characterClass PROPRIA */ @Size(max = 60) String raceId, @Size(max = 60) String classId,
        /* preenchido pelo backend */ Forged forged,
        @Size(max = 200) List<@NotNull InventoryEntry> inventory,
        @Valid Coins coins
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
        otherClasses = otherClasses == null ? List.of() : otherClasses.stream().map(c -> c.with(null)).toList();
        powers = powers == null ? List.of() : powers.stream().distinct().toList();
        defenses = defenses == null ? Defenses.NONE : defenses;
        forged = forged == null ? Forged.NONE : forged;
        inventory = inventory == null ? List.of() : List.copyOf(inventory);
        coins = coins == null ? Coins.NONE : coins;
        story = story == null ? Map.of() : story.entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** null para mortais. */
    public Divinity divinity() {
        return Divinity.of(divine);
    }

    /** Classes com os níveis de cada uma, a principal primeiro. */
    public List<ClassLevel> classes(int level) {
        if (characterClass == null) {
            return List.of();
        }
        int others = otherClasses.stream().mapToInt(ClassLevel::level).sum();
        return Stream.concat(Stream.of(new ClassLevel(characterClass, subclass, level - others)), otherClasses.stream())
                .map(c -> c.with(forged.characterClass())).toList();
    }

    /** As classes além da principal, com os traços da forja. */
    public List<ClassLevel> others() {
        return otherClasses.stream().map(c -> c.with(forged.characterClass())).toList();
    }

    public int levelIn(CharacterClass type, int level) {
        return classes(level).stream().filter(c -> c.characterClass() == type).mapToInt(ClassLevel::level).sum();
    }

    /** Nível na classe da subclasse, ou 0 para quem não a escolheu. */
    public int levelIn(Subclass subclass, int level) {
        return classes(level).stream().filter(c -> c.known() == subclass).mapToInt(ClassLevel::level).sum();
    }

    /** gained é a classe que recebeu o nível; a principal não aparece na lista, então nada muda nela. */
    CharacterSheet leveled(AbilityScores abilities, int maxHitPoints, CharacterClass gained, String chosenSubclass) {
        List<ClassLevel> otherClasses = new ArrayList<>(this.otherClasses.stream()
                .map(c -> c.characterClass() != gained ? c : chosenSubclass == null ? c.raised()
                        : new ClassLevel(gained, chosenSubclass, c.level() + 1)).toList());
        String subclass = gained == characterClass && chosenSubclass != null ? chosenSubclass : this.subclass;
        if (gained != characterClass && otherClasses.equals(this.otherClasses)) {
            otherClasses.add(new ClassLevel(gained, chosenSubclass, 1));
        }
        return copy(abilities, maxHitPoints, speedM, armorClassBonus, shield, weapons, powers, defenses, subclass, otherClasses, forged,
                inventory, coins);
    }

    private CharacterSheet copy(AbilityScores abilities, int maxHitPoints, double speedM, int armorClassBonus, boolean shield,
                                List<String> weapons, List<String> powers, Defenses defenses, String subclass,
                                List<ClassLevel> otherClasses, Forged forged, List<InventoryEntry> inventory, Coins coins) {
        return new CharacterSheet(name, playerName, race, background, alignment, characterClass, subclass, size, icon,
                imageAssetId, abilities, maxHitPoints, speedM, armor, shield, armorClassBonus, armorClassOverride,
                fightingStyle, attacksPerAction, weapons, spells, attacks, skills, expertise, extraProficiencies,
                extraWeapons, anySpell, story, notes, otherClasses, powers, defenses, divine, raceId, classId, forged, inventory, coins);
    }

    public CharacterSheet carrying(List<InventoryEntry> inventory, Coins coins) {
        return copy(abilities, maxHitPoints, speedM, armorClassBonus, shield, weapons, powers, defenses, subclass, otherClasses, forged,
                inventory, coins);
    }

    /** A subclasse mudou de nome na forja. */
    CharacterSheet renamed(String before, String after) {
        return copy(abilities, maxHitPoints, speedM, armorClassBonus, shield, weapons, powers, defenses, before.equals(subclass) ? after : subclass,
                otherClasses.stream().map(c -> before.equals(c.subclass()) ? new ClassLevel(c.characterClass(), after, c.level()) : c).toList(),
                forged, inventory, coins);
    }

    CharacterSheet with(Forged forged) {
        return copy(abilities, maxHitPoints, speedM, armorClassBonus, shield, weapons, powers, defenses, subclass, otherClasses, forged,
                inventory, coins);
    }

    /** Traços da classe principal; null para quem não tem classe. */
    public ClassTraits traits() {
        return characterClass == null ? null : new ClassLevel(characterClass, subclass, 1).with(forged.characterClass()).traits();
    }

    public String raceLabel() {
        return race != Race.OUTRA ? race.label() : forged.race() == null ? null : forged.race().name();
    }

    private Stream<Item> worn() {
        return inventory.stream().filter(InventoryEntry::active).map(InventoryEntry::item);
    }

    /** A armadura equipada do inventário; sem ela, a escolhida na ficha. null = sem armadura. */
    public ItemArmor wornArmor() {
        return worn().map(Item::armor).filter(Objects::nonNull).findFirst().orElse(armor == Armor.NENHUMA ? null
                : new ItemArmor(armor.proficiency(), armor.base(), armor.minStrength()));
    }

    public int itemSaveBonus() {
        return worn().mapToInt(Item::saveBonus).sum();
    }

    /**
     * A ficha com tudo que o personagem usa: itens ativos, raça e classe da forja. É esta que as regras leem; a original
     * continua sendo o que o jogador escreveu. Chamar uma vez só: os bônus se somam.
     */
    CharacterSheet outfitted(int level) {
        AbilityScores raised = abilities;
        Defenses all = forged.race() == null || race != Race.OUTRA ? defenses : defenses.and(forged.race().defenses());
        for (Item i : worn().toList()) {
            for (Map.Entry<String, Integer> e : i.minimumAbilities().entrySet()) {
                raised = raised.raisedTo(e.getKey(), e.getValue());
            }
            all = all.and(i.defenses());
        }
        Stream<CustomFeature> race = forged.race() == null || this.race != Race.OUTRA ? Stream.empty()
                : forged.race().features().stream().filter(f -> f.level() <= level);
        Stream<CustomFeature> classes = classes(level).stream().flatMap(c -> customFeatures(c).filter(f -> f.level() <= c.level()));
        List<String> powers = Stream.concat(Stream.concat(this.powers.stream(), worn().map(Item::powerId)),
                Stream.concat(race, classes).map(CustomFeature::powerId)).filter(Objects::nonNull).filter(p -> !p.isBlank()).distinct().toList();
        // Constituição maior vale para todos os níveis, como se sempre tivesse sido assim.
        int hitPoints = maxHitPoints + (raised.modifier("CON") - abilities.modifier("CON")) * level;
        return copy(raised, hitPoints, speedM + worn().mapToDouble(Item::speedBonusM).sum(),
                armorClassBonus + worn().mapToInt(Item::armorClassBonus).sum(), shield || worn().anyMatch(Item::shield),
                Stream.concat(weapons.stream(), worn().map(Item::weaponId)).filter(Objects::nonNull).distinct().toList(),
                powers, all, subclass, otherClasses, forged, inventory, coins);
    }

    /** Características criadas pelo Mestre para a classe e a subclasse. */
    Stream<CustomFeature> customFeatures(ClassLevel c) {
        CustomSubclass own = forged.subclass(c.traits().label(), c.subclass());
        return Stream.concat(c.characterClass() == CharacterClass.PROPRIA && c.custom() != null ? c.custom().features().stream() : Stream.empty(),
                own == null ? Stream.empty() : own.features().stream());
    }
}
