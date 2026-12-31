package com.tebm.v3.item;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record AddItemRequest(@NotBlank @Size(max = 80) String itemId, @Min(1) @Max(999) int quantity) {
    }

    public record ChangeItemRequest(@Min(1) @Max(InventoryEntry.MAX_QUANTITY) int quantity, boolean equipped, boolean attuned, @Size(max = 500) String notes) {
    }

    public record GiveItemRequest(@NotNull UUID characterId, @Min(1) @Max(InventoryEntry.MAX_QUANTITY) int quantity) {
    }
}
