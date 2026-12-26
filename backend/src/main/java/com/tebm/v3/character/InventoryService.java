package com.tebm.v3.character;

import com.tebm.v3.character.CharacterDtos.CharacterResponse;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.item.Coins;
import com.tebm.v3.item.InventoryDtos.AddItemRequest;
import com.tebm.v3.item.InventoryDtos.ChangeItemRequest;
import com.tebm.v3.item.InventoryDtos.GiveItemRequest;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.Pack;
import com.tebm.v3.item.Packing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** A mochila dos personagens no meio da sessão. Cada gesto é salvo sozinho e já vale na mesa. */
@Service
@Transactional
public class InventoryService {

    private static final int MAX = 200;

    private final CharacterRepository characters;
    private final CharacterService sheets;
    private final Arsenal arsenal;

    InventoryService(CharacterRepository characters, CharacterService sheets, Arsenal arsenal) {
        this.characters = characters;
        this.sheets = sheets;
        this.arsenal = arsenal;
    }

    public CharacterResponse add(UUID characterId, AddItemRequest r) {
        PlayerCharacter c = characters.require(characterId);
        Item item = arsenal.findItem(r.itemId());
        if (item == null) {
            throw new NotFoundException("Item não encontrado.");
        }
        return sheets.carry(c, room(Packing.with(c.getSheet().inventory(), item, r.quantity()), c), c.getSheet().coins());
    }

    public CharacterResponse change(UUID characterId, UUID key, ChangeItemRequest r) {
        PlayerCharacter c = characters.require(characterId);
        InventoryEntry before = require(c, key);
        Pack.Status status = CharacterRules.pack(c.getSheet(), c.getLevel(), arsenal).items().stream().filter(s -> s.key().equals(key))
                .findFirst().orElseThrow();
        if (r.equipped() && !before.equipped() && status.equipRefusal() != null) {
            throw new RuleViolationException(status.equipRefusal() + ".");
        }
        if (r.attuned() && !before.attuned()) {
            if (!before.item().attunement()) {
                throw new RuleViolationException(before.item().name() + " não pede sintonização.");
            }
            if (status.attuneRefusal() != null) {
                throw new RuleViolationException(status.attuneRefusal() + ".");
            }
        }
        String notes = r.notes() == null || r.notes().isBlank() ? null : r.notes().trim();
        return sheets.carry(c, c.getSheet().inventory().stream()
                .map(e -> e.key().equals(key) ? new InventoryEntry(key, e.item(), r.quantity(), r.equipped(), r.attuned(), notes) : e).toList(),
                c.getSheet().coins());
    }

    public CharacterResponse remove(UUID characterId, UUID key) {
        PlayerCharacter c = characters.require(characterId);
        require(c, key);
        return sheets.carry(c, c.getSheet().inventory().stream().filter(e -> !e.key().equals(key)).toList(), c.getSheet().coins());
    }

    /** Passa itens para outro personagem da campanha; chegam guardados e sem sintonia. */
    public CharacterResponse give(UUID characterId, UUID key, GiveItemRequest r) {
        PlayerCharacter from = characters.require(characterId);
        PlayerCharacter to = characters.require(r.characterId());
        InventoryEntry entry = require(from, key);
        if (from == to || !from.getCampaignId().equals(to.getCampaignId())) {
            throw new RuleViolationException("Escolha outro personagem da campanha.");
        }
        if (r.quantity() > entry.quantity()) {
            throw new RuleViolationException(from.getName() + " só tem " + entry.quantity() + ".");
        }
        sheets.carry(to, room(Packing.with(to.getSheet().inventory(), entry.item(), r.quantity()), to), to.getSheet().coins());
        return sheets.carry(from, Packing.without(from.getSheet().inventory(), key, r.quantity()), from.getSheet().coins());
    }

    public CharacterResponse coins(UUID characterId, Coins coins) {
        PlayerCharacter c = characters.require(characterId);
        return sheets.carry(c, c.getSheet().inventory(), coins);
    }

    private static List<InventoryEntry> room(List<InventoryEntry> next, PlayerCharacter c) {
        if (next.size() > MAX) {
            throw new RuleViolationException(c.getName() + " já carrega " + MAX + " itens diferentes.");
        }
        return next;
    }

    private static InventoryEntry require(PlayerCharacter c, UUID key) {
        return c.getSheet().inventory().stream().filter(e -> e.key().equals(key)).findFirst()
                .orElseThrow(() -> new NotFoundException("Este item não está na mochila de " + c.getName() + "."));
    }
}
