package com.tebm.v3.item;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pôr e tirar da mochila, juntando em um monte só o que é igual e está guardado. */
public final class Packing {

    private Packing() {
    }

    public static List<InventoryEntry> with(List<InventoryEntry> bag, Item item, int quantity) {
        List<InventoryEntry> next = new ArrayList<>(bag);
        for (int i = 0; i < next.size(); i++) {
            InventoryEntry e = next.get(i);
            if (e.item().id().equals(item.id()) && !e.equipped() && !e.attuned() && e.notes() == null) {
                next.set(i, e.with(Math.min(9999, e.quantity() + quantity), false, false, null));
                return next;
            }
        }
        next.add(new InventoryEntry(UUID.randomUUID(), item, quantity, false, false, null));
        return next;
    }

    public static List<InventoryEntry> without(List<InventoryEntry> bag, UUID key, int quantity) {
        return bag.stream().filter(e -> !e.key().equals(key) || e.quantity() > quantity)
                .map(e -> e.key().equals(key) ? e.with(e.quantity() - quantity, e.equipped(), e.attuned(), e.notes()) : e).toList();
    }
}
