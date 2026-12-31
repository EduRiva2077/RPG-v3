package com.tebm.v3.item;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Item que o personagem carrega. item é uma cópia feita pelo backend do livro ou da forja. */
public record InventoryEntry(@NotNull UUID key, @NotNull Item item, @Min(1) @Max(InventoryEntry.MAX_QUANTITY) int quantity, boolean equipped, boolean attuned,
                             @Size(max = 500) String notes) {

    public static final int MAX_QUANTITY = 9999;

    /** Os efeitos dele estão valendo. */
    public boolean active() {
        return equipped && (!item.attunement() || attuned);
    }

    public InventoryEntry with(Item item) {
        return new InventoryEntry(key, item, quantity, equipped, attuned, notes);
    }

    InventoryEntry with(int quantity, boolean equipped, boolean attuned, String notes) {
        return new InventoryEntry(key, item, quantity, equipped, attuned, notes);
    }
}
