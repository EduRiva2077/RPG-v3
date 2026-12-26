package com.tebm.v3.character;

import com.tebm.v3.character.CharacterDtos.CharacterResponse;
import com.tebm.v3.item.Coins;
import com.tebm.v3.item.InventoryDtos.AddItemRequest;
import com.tebm.v3.item.InventoryDtos.ChangeItemRequest;
import com.tebm.v3.item.InventoryDtos.GiveItemRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/characters/{characterId}")
public class InventoryController {

    private final InventoryService service;

    InventoryController(InventoryService service) {
        this.service = service;
    }

    @PostMapping("/inventory")
    public CharacterResponse add(@PathVariable UUID characterId, @Valid @RequestBody AddItemRequest request) {
        return service.add(characterId, request);
    }

    @PutMapping("/inventory/{key}")
    public CharacterResponse change(@PathVariable UUID characterId, @PathVariable UUID key, @Valid @RequestBody ChangeItemRequest request) {
        return service.change(characterId, key, request);
    }

    @DeleteMapping("/inventory/{key}")
    public CharacterResponse remove(@PathVariable UUID characterId, @PathVariable UUID key) {
        return service.remove(characterId, key);
    }

    @PostMapping("/inventory/{key}/give")
    public CharacterResponse give(@PathVariable UUID characterId, @PathVariable UUID key, @Valid @RequestBody GiveItemRequest request) {
        return service.give(characterId, key, request);
    }

    @PutMapping("/coins")
    public CharacterResponse coins(@PathVariable UUID characterId, @Valid @RequestBody Coins coins) {
        return service.coins(characterId, coins);
    }
}
