package com.tebm.v3.token;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Set;
import java.util.UUID;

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
            @Size(max = 4000) String notes
    ) {
    }

    /** Posição onde o Mestre soltou o token novo; o backend encaixa no espaço livre mais próximo. */
    public record CreateTokenRequest(@NotNull @Valid TokenRequest sheet, double x, double y) {
    }

    /** Resultado já somado dos dados físicos: negativo é dano, positivo é cura. */
    public record HitPointsRequest(@Min(-9999) @Max(9999) int delta) {
    }

    public record ConditionsRequest(@NotNull Set<@NotNull Condition> conditions) {
    }

    public record AbilityResponse(String code, int score, int modifier) {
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
            double speedM,
            double movementUsedM,
            Integer initiative,
            List<ConditionResponse> conditions,
            List<AbilityResponse> abilities,
            String notes
    ) {
        public static TokenResponse from(Token t) {
            AbilityScores a = t.getAbilities();
            return new TokenResponse(t.getId(), t.getName(), t.getSubtitle(), t.getKind(), t.getSize(),
                    t.getSize().spaceM(), t.getIcon(), t.getImageAssetId(), t.getX(), t.getY(), t.isHidden(),
                    t.getHitPoints() == 0, t.getHitPoints(), t.getMaxHitPoints(), t.getArmorClass(), t.getSpeedM(),
                    t.getMovementUsedM(), t.getInitiative(),
                    t.getConditions().stream().sorted().map(ConditionResponse::from).toList(),
                    List.of(ability("FOR", a.strength()), ability("DES", a.dexterity()),
                            ability("CON", a.constitution()), ability("INT", a.intelligence()),
                            ability("SAB", a.wisdom()), ability("CAR", a.charisma())),
                    t.getNotes());
        }

        private static AbilityResponse ability(String code, int score) {
            return new AbilityResponse(code, score, AbilityScores.modifier(score));
        }
    }
}
