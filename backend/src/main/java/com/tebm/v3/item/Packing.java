package com.tebm.v3.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pôr e tirar da mochila, juntando em um monte só o que é igual e está guardado. */
public final class Packing {

    private Packing() {
    }

    /** O que não cabe em um monte vai para outro: a soma nunca muda. */
    public static List<InventoryEntry> with(List<InventoryEntry> bag, Item item, int quantity) {
        List<InventoryEntry> next = new ArrayList<>(bag);
        int left = quantity;
        for (int i = 0; i < next.size() && left > 0; i++) {
            InventoryEntry e = next.get(i);
            if (e.item().id().equals(item.id()) && !e.equipped() && !e.attuned() && e.notes() == null) {
                int moved = Math.min(left, InventoryEntry.MAX_QUANTITY - e.quantity());
                next.set(i, e.with(e.quantity() + moved, false, false, null));
                left -= moved;
            }
        }
        while (left > 0) {
            int moved = Math.min(left, InventoryEntry.MAX_QUANTITY);
            next.add(new InventoryEntry(UUID.randomUUID(), item, moved, false, false, null));
            left -= moved;
        }
        return next;
    }

    /** Devolve uma unidade gasta ao monte de onde saiu; se ele não existe mais, recomeça com ela. */
    public static List<InventoryEntry> back(List<InventoryEntry> bag, InventoryEntry used) {
        if (bag.stream().anyMatch(e -> e.key().equals(used.key()) && e.quantity() < InventoryEntry.MAX_QUANTITY)) {
            return bag.stream().map(e -> e.key().equals(used.key())
                    ? e.with(e.quantity() + 1, e.equipped(), e.attuned(), e.notes()) : e).toList();
        }
        List<InventoryEntry> next = new ArrayList<>(bag);
        boolean taken = bag.stream().anyMatch(e -> e.key().equals(used.key()));
        next.add(new InventoryEntry(taken ? UUID.randomUUID() : used.key(), used.item(), 1, false, false, used.notes()));
        return next;
    }

    public static List<InventoryEntry> without(List<InventoryEntry> bag, UUID key, int quantity) {
        return bag.stream().filter(e -> !e.key().equals(key) || e.quantity() > quantity)
                .map(e -> e.key().equals(key) ? e.with(e.quantity() - quantity, e.equipped(), e.attuned(), e.notes()) : e).toList();
    }
}
