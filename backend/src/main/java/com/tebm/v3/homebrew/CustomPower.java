package com.tebm.v3.homebrew;

import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.Condition;

import java.util.List;

/**
 * Poder criado pelo Mestre. uses 0 = sem limite. saveDc null usa 8 + proficiência + saveDcAbility de quem usa.
 * classes (rótulos) e minLevel limitam quem pode ter.
 */
public record CustomPower(
        String id, String name, Power.Cost economy, int uses, Pool.Rest recovery, Power.Targets targets, Double rangeM,
        Power.Amount amount, String dice, int bonus, String damageType, String saveAbility, Integer saveDc,
        String saveDcAbility, boolean halfOnSave, Condition condition, ActiveEffect effect, boolean extraAction,
        List<String> classes, int minLevel, String description
) {

    /** abilityBonus é o modificador de saveDcAbility mais a proficiência. */
    public Power resolve(int abilityBonus) {
        return new Power(id, name, "Forja", economy, uses == 0 ? null : new Pool(id, name, uses, recovery), 1, false, targets,
                rangeM, amount, dice, bonus, null, damageType, saveAbility, saveDc == null ? 8 + abilityBonus : saveDc, halfOnSave,
                condition, effect, extraAction, description);
    }
}
