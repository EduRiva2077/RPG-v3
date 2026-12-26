package com.tebm.v3.character;

import com.tebm.v3.divine.DivineTraits;
import com.tebm.v3.power.Power;
import com.tebm.v3.action.AttackOption;
import com.tebm.v3.item.Pack;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CharacterDtos {

    private CharacterDtos() {
    }

    public record CharacterRequest(@NotNull @Valid CharacterSheet sheet, @Min(1) @Max(20) int level,
                                   @Min(0) @Max(9_999_999) int experience) {
    }

    public record Option(String id, String label) {
    }

    public record RaceOption(Race id, String label, String size, double speedM) {
    }

    /** Listas fixas do formulário. */
    public record SheetOptions(List<RaceOption> races, List<Option> armors, List<Option> skills, List<Option> proficiencies,
                               List<Option> fightingStyles) {
    }

    public record SkillResponse(Skill id, String label, String ability, int bonus) {
    }

    public record SaveResponse(String code, int score, int modifier, int save) {
    }

    public record SlotResponse(int level, int max) {
    }

    /** Valores calculados pelas regras a partir da ficha. */
    public record Derived(int armorClass, double speedM, int proficiencyBonus, int initiative, int passivePerception,
                          int attacksPerAction, String hitDice, int kiMax, List<SaveResponse> abilities,
                          List<SkillResponse> skills, List<AttackOption> attacks, String spellAbility, Integer spellSaveDc,
                          Integer spellAttackBonus, List<SlotResponse> slots, Integer preparedLimit, List<ClassLevel> classes,
                          List<Power> powers, /* null = mortal */ DivineTraits divinity,
                          /* com o que os itens mudam */ int maxHitPoints, Pack pack) {
    }

    /**
     * Ficha ainda não salva vista pelas regras. weapons, spells e attacks dizem por que cada id do compêndio ou da
     * forja não pode ser escolhido; quem não aparece está liberado.
     */
    public record SheetCheck(Derived derived, int suggestedHitPoints, List<String> violations, Map<String, String> weapons,
                             Map<String, String> spells, Map<String, String> attacks,
                             Map<String, String> powers) {
    }

    /** Característica do livro na ficha; source é a classe ou subclasse de onde vem. */
    public record SheetFeature(String source, int level, String title, String text, int page) {
    }

    /** Onde o personagem está; null fora de cena. */
    public record Location(UUID sceneId, String sceneName, UUID tokenId) {
    }

    public record CharacterResponse(UUID id, UUID campaignId, CharacterSheet sheet, int level, int experience,
                                    int levelExperience, Integer nextLevelExperience, boolean canLevelUp, int hitPoints,
                                    Derived derived, Location location) {
    }

    /** Classe que pode receber o próximo nível; refusal diz por que não. */
    public record ClassChoice(CharacterClass id, String label, int level, String refusal) {
    }

    /**
     * O que o próximo nível traz na classe escolhida. classLevel é o nível nela; subclasses só vem quando ainda falta
     * escolher uma.
     */
    public record LevelUpPreview(int level, CharacterClass characterClass, int classLevel, List<ClassChoice> classes,
                                 List<String> subclasses, int hitDie, int averageHitPoints, int constitution, boolean abilityIncrease,
                                 int proficiencyBonus, int attacksPerAction, List<SlotResponse> slots, List<SheetFeature> features) {
    }

    /**
     * hitDie é o resultado do dado de vida; null usa o valor médio. increases soma 2 pontos no total quando o nível
     * concede, ou vem vazio se o jogador escolheu um talento. characterClass null sobe a classe principal.
     */
    public record LevelUpRequest(@Min(1) @Max(12) Integer hitDie, Map<String, @NotNull @Min(1) @Max(2) Integer> increases,
                                 CharacterClass characterClass, @Size(max = 80) String subclass) {
    }

    public record ExperienceRequest(@Min(-9_999_999) @Max(9_999_999) int amount) {
    }

    public record PlaceRequest(@NotNull UUID characterId, double x, double y) {
    }

    public record Foe(UUID tokenId, String name, int experience) {
    }

    public record Spoils(List<Foe> foes, int total, List<Recipient> characters, String lastAward) {
    }

    public record Recipient(UUID id, String name, int level) {
    }

    /** total pode ser ajustado pelo Mestre; é dividido igualmente. */
    public record AwardRequest(@Min(1) @Max(9_999_999) int total, @NotEmpty @Size(max = 30) List<@NotNull UUID> characterIds,
                               @NotNull List<@NotNull UUID> foeIds) {
    }
}
