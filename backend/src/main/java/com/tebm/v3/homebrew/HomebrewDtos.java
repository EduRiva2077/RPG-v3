package com.tebm.v3.homebrew;

import com.tebm.v3.action.Economy;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.item.Item;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.Condition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class HomebrewDtos {

    private static final String DICE = "\\d{1,2}d\\d{1,3}";
    private static final String ABILITY = "FOR|DES|CON|INT|SAB|CAR";

    private HomebrewDtos() {
    }

    public record HomebrewResponse(List<Weapon> weapons, List<Spell> spells, List<CustomAttack> attacks,
                                   List<CustomPower> powers, List<Item> items, List<CustomRace> races, List<CustomClass> classes,
                                   List<CustomSubclass> subclasses, List<CustomBackground> backgrounds) {
    }

    public record WeaponRequest(
            @NotBlank @Size(max = 80) String name, boolean martial, boolean ranged,
            @NotNull @Pattern(regexp = DICE) String dice, @NotBlank @Size(max = 30) String damageType,
            boolean finesse, boolean light, boolean heavy, boolean twoHanded, boolean loading, boolean reach,
            @Pattern(regexp = DICE) String versatileDice,
            @DecimalMin("1.5") @DecimalMax("500") Double rangeM, @DecimalMin("1.5") @DecimalMax("1000") Double longRangeM,
            @Min(-5) @Max(10) int magicBonus, @Pattern(regexp = DICE) String extraDice, @Size(max = 30) String extraDamageType,
            @NotNull @Size(max = 12) List<@NotBlank String> classes
    ) {
    }

    public record SpellRequest(
            @NotBlank @Size(max = 80) String name, @Min(0) @Max(9) int level, @NotBlank @Size(max = 40) String school,
            @NotBlank @Size(max = 60) String castingTime, @DecimalMin("0") @DecimalMax("2000") double rangeM,
            @Size(max = 200) String components, @NotBlank @Size(max = 80) String duration, boolean concentration,
            @NotNull @Size(max = 12) List<@NotBlank String> classes,
            Spell.Shape shape, @DecimalMin("1.5") @DecimalMax("100") Double sizeM,
            @Pattern(regexp = ABILITY) String saveAbility, boolean halfOnSave, boolean attackRoll,
            @Pattern(regexp = DICE) String dice, boolean healing, boolean addsAbilityModifier,
            @Min(0) @Max(99) int flatBonus, @Size(max = 30) String damageType, @Pattern(regexp = DICE) String scalingDice,
            @NotBlank @Size(max = 4000) String description
    ) {
    }

    /** effect.name aparece na mesa; os outros campos do efeito são opcionais. */
    public record PowerRequest(
            @NotBlank @Size(max = 80) String name, @NotNull Power.Cost economy, @Min(0) @Max(99) int uses, Pool.Rest recovery,
            @NotNull Power.Targets targets, @DecimalMin("1.5") @DecimalMax("500") Double rangeM, @NotNull Power.Amount amount,
            @Pattern(regexp = DICE) String dice, @Min(0) @Max(500) int bonus, @Size(max = 30) String damageType,
            @Pattern(regexp = ABILITY) String saveAbility, @Min(1) @Max(40) Integer saveDc,
            @Pattern(regexp = ABILITY) String saveDcAbility, boolean halfOnSave, Condition condition,
            @Valid ActiveEffect effect, boolean extraAction, @NotNull @Size(max = 12) List<@NotBlank String> classes,
            @Min(1) @Max(20) int minLevel, @Size(max = 2000) String description
    ) {
    }

    public record AttackRequest(
            @NotBlank @Size(max = 80) String name, @Pattern(regexp = ABILITY) String ability, boolean proficient,
            @Min(-10) @Max(30) int attackBonus, @Pattern(regexp = DICE) String dice, boolean addsAbilityToDamage,
            @Min(-10) @Max(99) int damageBonus, @Size(max = 40) String damageType,
            @DecimalMin("1.5") @DecimalMax("30") Double reachM, @DecimalMin("1.5") @DecimalMax("500") Double rangeM,
            @DecimalMin("1.5") @DecimalMax("1000") Double longRangeM, boolean bonusAction,
            @NotNull @Size(max = 12) List<@NotBlank String> classes, @Min(1) @Max(20) int minLevel,
            @Size(max = 2000) String description
    ) {
        Economy economy() {
            return bonusAction ? Economy.BONUS : Economy.ACTION;
        }
    }
}
