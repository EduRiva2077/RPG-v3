package com.tebm.v3.character;

import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.homebrew.CustomClass;
import com.tebm.v3.homebrew.CustomRace;
import com.tebm.v3.homebrew.CustomSubclass;
import com.tebm.v3.homebrew.Forged;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Item;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Copia para a ficha os itens, a raça e a classe que ela cita, sempre da fonte: a tela só manda os ids. */
@Component
class Wardrobe {

    private final Arsenal arsenal;

    Wardrobe(Arsenal arsenal) {
        this.arsenal = arsenal;
    }

    /** current é a ficha salva, de onde vem a cópia do que já saiu da forja; null para um personagem novo. */
    CharacterSheet dress(UUID campaignId, CharacterSheet s, CharacterSheet current) {
        Forged before = current == null ? Forged.NONE : current.forged();
        CustomRace race = arsenal.findRace(s.raceId());
        if (race == null && s.raceId() != null && before.race() != null && s.raceId().equals(before.race().id())) {
            race = before.race();
        }
        CustomClass type = arsenal.findClass(s.classId());
        if (type == null && s.classId() != null && before.characterClass() != null && s.classId().equals(before.characterClass().id())) {
            type = before.characterClass();
        }
        Forged own = new Forged(s.race() == Race.OUTRA ? race : null, type, List.of());
        CharacterSheet next = s.with(own);
        List<CustomSubclass> live = arsenal.list(campaignId).subclasses();
        for (CustomSubclass old : before.subclasses()) {
            String name = live.stream().filter(x -> x.id().equals(old.id())).map(CustomSubclass::name).findFirst().orElse(old.name());
            next = name.equals(old.name()) ? next : next.renamed(old.name(), name);
        }
        List<CustomSubclass> forge = Stream.concat(live.stream(), before.subclasses().stream()).toList();
        List<CustomSubclass> subclasses = next.classes(Experience.MAX_LEVEL).stream()
                .map(c -> new Forged(null, null, forge).subclass(c.label(), c.subclass())).filter(Objects::nonNull).distinct().toList();
        return next.with(new Forged(own.race(), own.characterClass(), subclasses))
                .carrying(s.inventory().stream().map(e -> e.with(item(e, current))).toList(), s.coins());
    }

    private Item item(InventoryEntry entry, CharacterSheet current) {
        String id = entry.item().id();
        Item item = id == null ? null : arsenal.findItem(id);
        return item != null ? item : current == null ? unknown(entry) : current.inventory().stream().map(InventoryEntry::item)
                .filter(i -> Objects.equals(i.id(), id)).findFirst().orElseGet(() -> unknown(entry));
    }

    private static Item unknown(InventoryEntry entry) {
        throw new RuleViolationException("O item " + entry.item().name() + " não existe mais.");
    }
}
