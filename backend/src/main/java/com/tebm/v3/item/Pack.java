package com.tebm.v3.item;

import com.tebm.v3.token.CreatureSize;

import java.util.List;
import java.util.UUID;

/**
 * A mochila vista pelas regras: peso, limite e o que cada item permite. refusals dizem por que não dá para equipar ou
 * sintonizar; null quando dá.
 */
public record Pack(double weightKg, double capacityKg, boolean overloaded, int attuned, int attunementLimit, List<Status> items) {

    public static final int ATTUNEMENT_LIMIT = 3;

    public record Status(UUID key, boolean active, boolean equippable, String equipRefusal, String attuneRefusal) {
    }

    /** Capacidade de carga: 7,5 kg por ponto de Força, dobrando a cada tamanho acima de Médio. */
    public static double capacityKg(int strength, CreatureSize size) {
        double factor = switch (size) {
            case TINY -> 0.5;
            case SMALL, MEDIUM -> 1;
            case LARGE -> 2;
            case HUGE -> 4;
            case GARGANTUAN -> 8;
        };
        return 7.5 * strength * factor;
    }

    public static double weightKg(List<InventoryEntry> items, Coins coins) {
        double total = items.stream().mapToDouble(e -> e.item().weightKg() * e.quantity()).sum() + coins.weightKg();
        return Math.round(total * 100) / 100.0;
    }
}
