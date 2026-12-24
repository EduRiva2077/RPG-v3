package com.tebm.v3.action;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.compendium.Spell;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ActionDtos {

    private ActionDtos() {
    }

    public enum Cover {
        NONE(0), HALF(2), THREE_QUARTERS(5);

        private final int bonus;

        Cover(int bonus) {
            this.bonus = bonus;
        }

        int bonus() {
            return bonus;
        }
    }

    public enum RollMode { NORMAL, ADVANTAGE, DISADVANTAGE }

    /** Opções do token: ataques prontos (armas já calculadas) e magias. */
    public record OptionsResponse(List<AttackOption> attacks, List<SpellOption> spells, Turn turn) {
    }

    public record SpellOption(Spell spell, String blocked) {
    }

    /** O que resta do turno; null quando não há cobrança (criaturas e fora de combate). */
    public record Turn(boolean actionUsed, int attacksLeft, int attacksPerAction, boolean bonusUsed, boolean reactionUsed,
                       int ki, int kiMax) {
    }

    /** attack é o índice em OptionsResponse.attacks; spellId substitui attack em ataques mágicos. */
    public record AttackRequest(
            @NotNull UUID attackerId, @NotNull UUID targetId, Integer attack, String spellId,
            @Min(1) @Max(9) Integer slotLevel, boolean spendSlot, @NotNull Cover cover,
            /* Decisão do Mestre por cima do que a regra encontrou; null segue a regra. */ RollMode forceMode,
            @Size(max = 2) List<@NotNull @Min(1) @Max(20) Integer> d20,
            /* Soma dos dados de dano, sem modificadores */ @Min(0) @Max(999) Integer damageDice
    ) {
    }

    public record AttackPreview(
            String name, double distanceM, String rangeText, boolean allowed, String reason, RollMode mode,
            List<String> notes, int bonus, int targetArmorClass, String dice, int damageBonus, String damageType
    ) {
        AttackPreview refused(String why) {
            return new AttackPreview(name, distanceM, rangeText, false, why, mode, notes, bonus, targetArmorClass, dice,
                    damageBonus, damageType);
        }
    }

    public record AttackRoll(int d20, int total, boolean hit, boolean critical, String dice, int damageBonus) {
    }

    /** roll só vem quando os dados foram informados; board só vem quando a ação foi concluída. */
    public record AttackResponse(AttackPreview preview, AttackRoll roll, Integer damage, BoardResponse board) {
    }

    /** x/y é o ponto escolhido no mapa; targetIds restringe os alvos encontrados na área. */
    public record SpellRequest(
            @NotNull UUID casterId, @NotNull String spellId, @Min(1) @Max(9) Integer slotLevel, boolean spendSlot,
            double x, double y, List<@NotNull UUID> targetIds,
            /* d20 natural de cada resistência */ Map<UUID, @Min(1) @Max(20) Integer> saves,
            @Min(0) @Max(999) Integer dice
    ) {
    }

    public record SpellTarget(UUID tokenId, String name, Integer saveBonus, boolean autoFail, String note) {
    }

    public record SpellPreview(
            String name, double distanceM, boolean allowed, String reason, Area area, List<SpellTarget> targets,
            String saveAbility, int saveDc, boolean halfOnSave, String dice, int diceBonus, String damageType,
            boolean healing, String endsConcentration
    ) {
    }

    /** Geometria pronta para desenhar. angle em graus, 0 = direita. */
    public record Area(Spell.Shape shape, double sizeM, double x, double y, double angle) {
    }

    public record SpellResponse(SpellPreview preview, BoardResponse board) {
    }

    public enum TurnAction { DASH, DODGE, DISENGAGE, STAND_UP, SHORT_REST, LONG_REST, EXTRA_ACTION }

    public record TurnActionRequest(@NotNull TurnAction action) {
    }

    public record D20Request(@Min(1) @Max(20) int d20) {
    }

    public record SlotsRequest(@Min(1) @Max(9) int level, @Min(0) @Max(9) int used) {
    }
}
