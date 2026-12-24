package com.tebm.v3.action;

import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenKind;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Transforma armas da ficha em ataques calculados. Supõe proficiência com as armas escolhidas. */
@Component
class Attacks {

    private final Compendium compendium;

    Attacks(Compendium compendium) {
        this.compendium = compendium;
    }

    List<Attack> of(Token token) {
        List<Attack> attacks = new ArrayList<>(token.getAttacks());
        for (String id : token.getWeapons()) {
            Weapon weapon = compendium.findWeapon(id);
            if (weapon != null) {
                attacks.add(attack(token, weapon, weapon.name(), weapon.dice()));
                if (weapon.versatileDice() != null) {
                    attacks.add(attack(token, weapon, weapon.name() + " (duas mãos)", weapon.versatileDice()));
                }
            }
        }
        if (token.getKind() == TokenKind.PLAYER || attacks.isEmpty()) {
            int strength = token.getAbilities().modifier("FOR");
            attacks.add(new Attack("Ataque desarmado", 1.5, null, null, strength + token.getProficiencyBonus(), null,
                    Math.max(0, 1 + strength), "concussão"));
        }
        return attacks;
    }

    private static Attack attack(Token token, Weapon weapon, String name, String dice) {
        int strength = token.getAbilities().modifier("FOR");
        int dexterity = token.getAbilities().modifier("DES");
        int modifier = weapon.finesse() ? Math.max(strength, dexterity) : weapon.ranged() ? dexterity : strength;
        boolean flat = !dice.contains("d");
        return new Attack(name, weapon.reachM(), weapon.rangeM(), weapon.longRangeM(),
                modifier + token.getProficiencyBonus(), flat ? null : dice,
                modifier + (flat ? Integer.parseInt(dice) : 0), weapon.damageType());
    }
}
