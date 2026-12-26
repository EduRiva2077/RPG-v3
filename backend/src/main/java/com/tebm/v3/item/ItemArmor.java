package com.tebm.v3.item;

import com.tebm.v3.character.Armor;
import com.tebm.v3.character.Proficiency;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Armadura vestível. O tipo decide quanto de Destreza entra: tudo na leve, até +2 na média, nada na pesada. */
public record ItemArmor(@NotNull Proficiency type, @Min(10) @Max(20) int base, @Min(0) @Max(20) int minStrength) {

    public static ItemArmor of(Armor a) {
        return new ItemArmor(a.proficiency(), a.base(), a.minStrength());
    }

    public int armorClass(int dexterity) {
        return base + (type == Proficiency.ARMADURA_LEVE ? dexterity : type == Proficiency.ARMADURA_MEDIA ? Math.min(2, dexterity) : 0);
    }
}
