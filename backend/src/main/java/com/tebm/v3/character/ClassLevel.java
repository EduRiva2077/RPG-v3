package com.tebm.v3.character;

import com.tebm.v3.homebrew.CustomClass;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Níveis em uma classe. subclass é o nome do livro, da forja ou um texto livre; custom só existe na classe própria. */
public record ClassLevel(@NotNull CharacterClass characterClass, @Size(max = 80) String subclass, @Min(1) @Max(19) int level,
                         CustomClass custom) {

    ClassLevel(CharacterClass characterClass, String subclass, int level) {
        this(characterClass, subclass, level, null);
    }

    public ClassTraits traits() {
        return characterClass == CharacterClass.PROPRIA && custom != null ? custom : characterClass;
    }

    Subclass known() {
        return Subclass.find(characterClass, subclass);
    }

    ClassLevel raised() {
        return new ClassLevel(characterClass, subclass, level + 1, custom);
    }

    ClassLevel with(CustomClass custom) {
        return new ClassLevel(characterClass, subclass, level, characterClass == CharacterClass.PROPRIA ? custom : null);
    }

    public String label() {
        return traits().label();
    }

    private boolean arcane() {
        return known() != null && known().thirdCaster();
    }

    /** Espaços como se esta fosse a única classe. */
    int[] slots() {
        return arcane() ? CharacterClass.thirdCasterSlots(level) : traits().slots(level);
    }

    int casterLevels() {
        return arcane() ? level / 3 : traits().casterLevels(level);
    }

    /** null para quem não conjura. */
    String spellAbility() {
        return arcane() ? "INT" : traits().spellAbility();
    }

    /** Lista de magias que esta classe usa; null quando só valem as marcadas para ela. */
    String spellList() {
        return arcane() ? CharacterClass.MAGO.label() : traits().spellList();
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
