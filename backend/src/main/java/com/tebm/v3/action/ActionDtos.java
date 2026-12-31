package com.tebm.v3.action;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import com.tebm.v3.power.Power;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.item.Item;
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
    public record OptionsResponse(List<AttackOption> attacks, List<SpellOption> spells, Turn turn, List<PowerOption> powers,
                                  /* criatura do livro com o mesmo nome, ainda não ligada ao token; ou null */ Book book,
                                  /* por que cada ação de turno não cabe agora; as que cabem não aparecem */ Map<TurnAction, String> refusals,
                                  List<ItemOption> items) {
    }

    /** Item gasto ao usar que o personagem carrega. */
    public record ItemOption(UUID key, Item item, int quantity, String blocked) {
    }

    /** amount é a soma dos dados de cura; targetId null usa no próprio personagem. */
    public record UseItemRequest(@NotNull UUID key, UUID targetId, @Min(1) @Max(999) Integer amount) {
    }

    public record Book(String id, String name) {
    }

    /** used conta usos gastos da reserva; blocked diz por que não dá para usar agora. */
    public record PowerOption(Power power, int used, String blocked) {
    }

    /** amount é a soma dos dados; amounts reparte cura entre alvos; saves é o d20 natural de cada resistência. */
    public record PowerRequest(
            @NotNull String powerId, @Min(1) @Max(99) Integer cost, @Size(max = 60) List<@NotNull UUID> targetIds,
            @Min(0) @Max(999) Integer amount, Map<UUID, @Min(0) @Max(999) Integer> amounts,
            Map<UUID, @Min(1) @Max(20) Integer> saves
    ) {
    }

    public record PowerTarget(UUID tokenId, String name, Integer saveBonus, boolean autoFail, String note, String problem) {
    }

    /** budget é quanto pode ser repartido; null quando o poder não reparte. */
    public record PowerPreview(Power power, String blocked, Integer budget, List<PowerTarget> targets) {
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
            /* Soma dos dados da arma, sem modificadores */ @Min(0) @Max(999) Integer damageDice,
            /* Soma dos dados das outras partes, por id; as opcionais só contam se estiverem aqui */
            Map<String, @Min(0) @Max(999) Integer> extraDamage,
            /* 0, 0,5, 1 ou 2 no lugar das defesas do alvo; null segue as defesas */ @DecimalMin("0") @DecimalMax("2") Double forceFactor
    ) {
    }

    public record AttackPreview(
            String name, double distanceM, String rangeText, boolean allowed, String reason, RollMode mode,
            List<String> notes, int bonus, int targetArmorClass, String dice, int damageBonus, String damageType,
            int criticalFrom, boolean melee
    ) {
        AttackPreview refused(String why) {
            return new AttackPreview(name, distanceM, rangeText, false, why, mode, notes, bonus, targetArmorClass, dice,
                    damageBonus, damageType, criticalFrom, melee);
        }
    }

    public record AttackRoll(int d20, int total, boolean hit, boolean critical, String dice, int damageBonus,
                             List<DamagePart> parts) {
        AttackRoll with(List<DamagePart> parts) {
            return new AttackRoll(d20, total, hit, critical, dice, damageBonus, parts);
        }
    }

    /**
     * Uma parcela do dano, cada uma com seu tipo. A primeira é a do ataque (damageDice); as outras vão em extraDamage.
     * factor é o efeito das defesas do alvo: 0, 0,5, 1 ou 2.
     */
    public record DamagePart(String id, String label, String dice, int bonus, String type, double factor, boolean optional,
                             boolean selected) {
    }

    /** roll só vem quando os dados foram informados; board só vem quando a ação foi concluída. */
    public record AttackResponse(AttackPreview preview, AttackRoll roll, Integer damage,
                                 /* id do poder que acompanha o golpe, como veneno; ou null */ String effect, BoardResponse board) {
    }

    /** x/y é o ponto escolhido no mapa; targetIds restringe os alvos encontrados na área. */
    public record SpellRequest(
            @NotNull UUID casterId, @NotNull String spellId, @Min(1) @Max(9) Integer slotLevel, boolean spendSlot,
            double x, double y, List<@NotNull UUID> targetIds,
            /* d20 natural de cada resistência */ Map<UUID, @Min(1) @Max(20) Integer> saves,
            @Min(0) @Max(999) Integer dice,
            /* o Mestre aplica o dano sem as defesas dos alvos */ boolean ignoreDefenses
    ) {
    }

    public record SpellTarget(UUID tokenId, String name, Integer saveBonus, boolean autoFail, String note, double factor) {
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
