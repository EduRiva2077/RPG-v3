package com.tebm.v3.item;

import com.tebm.v3.token.Defenses;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * Item do livro ou da forja. Os bônus valem só enquanto está equipado e, se exigir, sintonizado. O que o sistema não
 * calcula fica em description. weaponId e powerId trazem a arma e o poder junto.
 */
public record Item(
        String id, @NotBlank @Size(max = 80) String name, @NotNull Type type, @Size(max = 40) String rarity, boolean attunement,
        @DecimalMin("0") @DecimalMax("1000") double weightKg, @Size(max = 30) String price,
        @Min(0) @Max(3) int armorClassBonus, @Min(0) @Max(3) int saveBonus, @DecimalMin("0") @DecimalMax("9") double speedBonusM,
        /* o valor da habilidade passa a ser pelo menos este */
        @Size(max = 6) Map<@NotNull String, @NotNull @Min(10) @Max(30) Integer> minimumAbilities,
        Defenses defenses, @Valid ItemArmor armor, boolean shield, @Size(max = 60) String weaponId, @Size(max = 60) String powerId,
        /* gasto ao usar */ boolean consumable, @Pattern(regexp = "\\d{1,2}d\\d{1,3}") String healDice, @Min(0) @Max(200) int healBonus,
        @Size(max = 6000) String description, int page
) {

    public enum Type {
        EQUIPAMENTO("Equipamento"), ARMA("Arma"), ARMADURA("Armadura"), ESCUDO("Escudo"), ANEL("Anel"), BASTAO("Bastão"), CAJADO("Cajado"),
        VARINHA("Varinha"), POCAO("Poção"), PERGAMINHO("Pergaminho"), MARAVILHOSO("Item maravilhoso");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public Item {
        name = name == null ? null : name.trim();
        minimumAbilities = minimumAbilities == null ? Map.of() : Map.copyOf(minimumAbilities);
        defenses = defenses == null ? Defenses.NONE : defenses;
    }

    /** Tem algo que só vale vestido ou empunhado. */
    public boolean equippable() {
        return !consumable && (type != Type.EQUIPAMENTO || attunement);
    }

    public boolean heals() {
        return healDice != null || healBonus > 0;
    }
}
