package com.tebm.v3.character;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Níveis em uma classe. subclass é o nome do livro ou um texto livre do Mestre. */
public record ClassLevel(@NotNull CharacterClass characterClass, @Size(max = 80) String subclass, @Min(1) @Max(19) int level) {

    Subclass known() {
        return Subclass.find(characterClass, subclass);
    }

    ClassLevel raised() {
        return new ClassLevel(characterClass, subclass, level + 1);
    }

    /** Espaços como se esta fosse a única classe. */
    int[] slots() {
        return known() != null && known().thirdCaster() ? CharacterClass.thirdCasterSlots(level) : characterClass.slots(level);
    }

    /** null para quem não conjura. */
    String spellAbility() {
        return known() != null && known().thirdCaster() ? "INT" : characterClass.spellAbility();
    }

    /** Lista de magias que esta classe usa. */
    String spellList() {
        return known() != null && known().thirdCaster() ? CharacterClass.MAGO.label() : characterClass.label();
    }

    int highestSpell() {
        int highest = 0;
        int[] slots = slots();
        for (int i = 0; i < slots.length; i++) {
            highest = slots[i] > 0 ? i + 1 : highest;
        }
        return highest;
    }
}
