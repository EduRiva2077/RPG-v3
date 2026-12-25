package com.tebm.v3.token;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.divine.DivineSheet;
import com.tebm.v3.divine.DivineTraits;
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
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class TokenDtos {

    private TokenDtos() {
    }

    public record TokenRequest(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 120) String subtitle,
            @NotNull TokenKind kind,
            @NotNull CreatureSize size,
            @NotBlank @Size(max = 20) String icon,
            UUID imageAssetId,
            boolean hidden,
            @Min(1) @Max(9999) int maxHitPoints,
            @Min(0) @Max(50) int armorClass,
            @DecimalMin("0") @DecimalMax("100") double speedM,
            @Min(-20) @Max(60) Integer initiative,
            @NotNull @Valid AbilityScores abilities,
            @Size(max = 4000) String notes,
            @Min(0) @Max(20) int level,
            CharacterClass characterClass,
            @Min(2) @Max(9) Integer proficiencyBonus,
            Map<String, Integer> saveBonuses,
            @Size(max = 20) List<@NotNull @Valid Attack> attacks,
            @Size(max = 20) List<@NotNull String> weapons,
            @Size(max = 120) List<@NotNull String> spells,
            @Min(0) @Max(1_000_000) int experiencePoints,
            Defenses defenses,
            /* null = mortal */ @Valid DivineSheet divine
    ) {
    }

    /** Traz um personagem de outra cena da campanha. */
    public record ImportTokenRequest(@NotNull UUID tokenId, double x, double y) {
    }

    public record TemporaryHitPointsRequest(@Min(1) @Max(999) int amount) {
    }

    /** Aliado sem ficha que está em outra cena. */
    public record TravelerResponse(UUID tokenId, String name, String subtitle, TokenKind kind, String sceneName) {
    }

    /** Posição onde o Mestre soltou o token novo; o backend encaixa no espaço livre mais próximo. */
    public record CreateTokenRequest(@NotNull @Valid TokenRequest sheet, double x, double y,
                                     /* id do bestiário; null para criatura do Mestre */ @Size(max = 80) String creature) {
    }

    /** Resultado já somado dos dados físicos: negativo é dano, positivo é cura. */
    public record HitPointsRequest(
            @Min(-9999) @Max(9999) int delta,
            /* com o tipo, o dano passa pelas defesas do alvo; null aplica o valor como veio */ @Size(max = 30) String damageType,
            boolean magical) {
    }

    public record ExhaustionRequest(@Min(0) @Max(6) int level) {
    }

    public record ResourceRequest(@NotBlank @Size(max = 60) String pool, @Min(0) @Max(200) int used) {
    }

    public record CreatureRequest(@NotBlank @Size(max = 80) String creature) {
    }

    public record ConditionsRequest(@NotNull Set<@NotNull Condition> conditions) {
    }

    public record AbilityResponse(String code, int score, int modifier, int save, /* o valor da ficha */ int base) {
    }

    public record SlotResponse(int level, int max, int used) {
    }

    public record ConditionResponse(Condition id, String label) {
        static ConditionResponse from(Condition c) {
            return new ConditionResponse(c, c.label());
        }
    }

    public record TokenResponse(
            UUID id,
            String name,
            String subtitle,
            TokenKind kind,
            CreatureSize size,
            double spaceM,
            String icon,
            UUID imageAssetId,
            double x,
            double y,
            boolean hidden,
            boolean defeated,
            int hitPoints,
            int maxHitPoints,
            int armorClass,
            double baseSpeedM,
            /* inclui a Disparada */ double speedM,
            double movementUsedM,
            Integer initiative,
            List<ConditionResponse> conditions,
            List<AbilityResponse> abilities,
            String notes,
            int level,
            CharacterClass characterClass,
            int proficiencyBonus,
            Map<String, Integer> saveBonuses,
            List<Attack> attacks,
            List<String> weapons,
            List<String> spells,
            int spellAttackBonus,
            int spellSaveDc,
            List<SlotResponse> slots,
            String stance,
            boolean dead,
            boolean stable,
            int deathSuccesses,
            int deathFailures,
            String concentration,
            Integer concentrationDc,
            UUID characterId,
            int temporaryHitPoints,
            int experiencePoints,
            boolean experienceToGive,
            /* sem a exaustão, para o formulário */ int baseMaxHitPoints,
            /* com os efeitos ativos */ int currentArmorClass,
            Defenses defenses,
            Defenses currentDefenses,
            int exhaustion,
            List<ActiveEffect> effects,
            /* da ficha, sem o bônus divino */ int baseProficiencyBonus,
            DivineSheet divine,
            /* null = mortal */ DivineTraits divinity
    ) {
        public static TokenResponse from(Token t) {
            return new TokenResponse(t.getId(), t.getName(), t.getSubtitle(), t.getKind(), t.getSize(),
                    t.getSize().spaceM(), t.getIcon(), t.getImageAssetId(), t.getX(), t.getY(), t.isHidden(),
                    t.getHitPoints() == 0, t.getHitPoints(), t.getMaxHitPoints(), t.getArmorClass(), t.getSpeedM(), t.movementAllowanceM(),
                    t.getMovementUsedM(), t.getInitiative(),
                    t.getConditions().stream().sorted().map(ConditionResponse::from).toList(),
                    Stream.of("FOR", "DES", "CON", "INT", "SAB", "CAR").map(code -> new AbilityResponse(code,
                            t.getAbilities().score(code), t.getAbilities().modifier(code), t.saveBonus(code),
                            t.getSheetAbilities().score(code))).toList(),
                    t.getNotes(), t.getLevel(), t.getCharacterClass(), t.getProficiencyBonus(), t.getSaveBonuses(),
                    t.getAttacks(), t.getWeapons(), t.getSpells(), t.spellAttackBonus(), t.spellSaveDc(),
                    IntStream.rangeClosed(1, 9).filter(l -> t.slotsMax(l) > 0)
                            .mapToObj(l -> new SlotResponse(l, t.slotsMax(l), t.slotsUsed(l))).toList(),
                    t.getStance() == null ? null : t.getStance().label(), t.isDead(), t.isStable(),
                    t.getDeathSuccesses(), t.getDeathFailures(), t.getConcentration(), t.getConcentrationDc(),
                    t.getCharacterId(), t.getTemporaryHitPoints(), t.getExperiencePoints(), t.hasExperienceToGive(),
                    t.getSheetHitPoints(), t.currentArmorClass(), t.getDefenses(), t.currentDefenses(), t.getExhaustion(), t.getEffects(),
                    t.getSheetProficiency(), t.getDivine(), DivineTraits.of(t.divinity(), t.getAbilities(), t.getProficiencyBonus()));
        }
    }
}
