package com.tebm.v3.character;

import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.homebrew.CustomAttack;

import java.util.ArrayList;
import java.util.List;

/** Valores derivados e limites de uma ficha: Livro do Jogador, capítulos 1, 3, 5 e 10. */
public final class CharacterRules {

    private CharacterRules() {
    }

    public static boolean unarmored(CharacterSheet s) {
        return s.armor() == Armor.NENHUMA;
    }

    /** Artes Marciais e Movimento sem Armadura valem só sem armadura e sem escudo. */
    public static boolean monkInForm(CharacterSheet s) {
        return s.characterClass() == CharacterClass.MONGE && unarmored(s) && !s.shield();
    }

    public static int martialArtsDie(int level) {
        return level >= 17 ? 10 : level >= 11 ? 8 : level >= 5 ? 6 : 4;
    }

    public static boolean isMonkWeapon(Weapon w) {
        return w.id().equals("espada-curta") || (w.isSimple() && !w.ranged() && !w.heavy() && !w.twoHanded());
    }

    public static int armorClass(CharacterSheet s) {
        if (s.armorClassOverride() != null) {
            return s.armorClassOverride();
        }
        int dexterity = s.abilities().modifier("DES");
        int base = s.armor().armorClass(dexterity);
        if (s.characterClass() == CharacterClass.BARBARO && unarmored(s)) {
            base = Math.max(base, 10 + dexterity + s.abilities().modifier("CON"));
        }
        if (monkInForm(s)) {
            base = Math.max(base, 10 + dexterity + s.abilities().modifier("SAB"));
        }
        boolean defense = s.fightingStyle() == FightingStyle.DEFESA && !unarmored(s);
        return base + (s.shield() ? 2 : 0) + (defense ? 1 : 0) + s.armorClassBonus();
    }

    public static double speedM(CharacterSheet s, int level) {
        double speed = s.speedM();
        if (monkInForm(s) && level >= 2) {
            speed += level >= 18 ? 9 : level >= 14 ? 7.5 : level >= 10 ? 6 : level >= 6 ? 4.5 : 3;
        }
        if (s.characterClass() == CharacterClass.BARBARO && level >= 5 && !s.armor().heavy()) {
            speed += 3;
        }
        boolean dwarf = s.race() == Race.ANAO_DA_COLINA || s.race() == Race.ANAO_DA_MONTANHA;
        if (s.armor().minStrength() > s.abilities().strength() && !dwarf) {
            speed -= 3;
        }
        return Math.max(0, speed);
    }

    public static int attacksPerAction(CharacterSheet s, int level) {
        return s.attacksPerAction() != null ? s.attacksPerAction()
                : s.characterClass() == null ? 1 : s.characterClass().attacksPerAction(level);
    }

    public static int kiMax(CharacterSheet s, int level) {
        return s.characterClass() == CharacterClass.MONGE && level >= 2 ? level : 0;
    }

    public static int skillBonus(CharacterSheet s, int level, Skill skill) {
        int proficiency = CharacterClass.proficiencyBonus(level);
        int times = s.expertise().contains(skill) ? 2 : s.skills().contains(skill) ? 1 : 0;
        return s.abilities().modifier(skill.ability()) + times * proficiency;
    }

    /** Magias preparadas por dia; null para quem não prepara. */
    public static Integer preparedLimit(CharacterSheet s, int level) {
        if (s.characterClass() == null) {
            return null;
        }
        return switch (s.characterClass()) {
            case CLERIGO, DRUIDA, MAGO -> Math.max(1, level + s.abilities().modifier(s.characterClass().spellAbility()));
            case PALADINO -> level < 2 ? null : Integer.valueOf(Math.max(1, level / 2 + s.abilities().modifier("CAR")));
            default -> null;
        };
    }

    public static boolean has(CharacterSheet s, Proficiency p) {
        boolean dwarven = s.race() == Race.ANAO_DA_MONTANHA && (p == Proficiency.ARMADURA_LEVE || p == Proficiency.ARMADURA_MEDIA);
        return dwarven || s.extraProficiencies().contains(p)
                || (s.characterClass() != null && s.characterClass().proficiencies().contains(p));
    }

    /** Por que o personagem não pode usar a arma; null quando pode. */
    public static String weaponRefusal(CharacterSheet s, Weapon w) {
        if (s.extraWeapons().contains(w.id())) {
            return null;
        }
        if (!w.classes().isEmpty()) {
            return allows(w.classes(), s) ? null : w.name() + " é só para " + String.join(", ", w.classes());
        }
        boolean proficient = s.characterClass() == null
                || has(s, w.isSimple() ? Proficiency.ARMAS_SIMPLES : Proficiency.ARMAS_MARCIAIS)
                || s.characterClass().weapons().contains(w.id()) || s.race().weapons().contains(w.id());
        return proficient ? null : s.characterClass().label() + " não tem proficiência com " + w.name();
    }

    public static String attackRefusal(CharacterSheet s, int level, CustomAttack a) {
        if (!a.classes().isEmpty() && !allows(a.classes(), s)) {
            return a.name() + " é só para " + String.join(", ", a.classes());
        }
        return level < a.minLevel() ? a.name() + " exige o " + a.minLevel() + "º nível" : null;
    }

    public static String spellRefusal(CharacterSheet s, int level, Spell spell) {
        if (s.anySpell()) {
            return null;
        }
        CharacterClass c = s.characterClass();
        if (c == null || c.spellAbility() == null) {
            return (c == null ? "Quem não tem classe" : c.label()) + " não conjura " + spell.name();
        }
        if (!spell.classes().isEmpty() && !spell.classes().contains(c.label())) {
            return spell.name() + " não está na lista de " + c.label();
        }
        int highest = 0;
        int[] slots = c.slots(level);
        for (int i = 0; i < slots.length; i++) {
            highest = slots[i] > 0 ? i + 1 : highest;
        }
        return spell.level() > highest ? spell.name() + " é de " + spell.level() + "º nível; " + c.label() + " de nível "
                + level + (highest == 0 ? " ainda não conjura" : " chega ao " + highest + "º") : null;
    }

    /** Tudo que impede salvar a ficha. */
    static List<String> violations(CharacterSheet s, int level, Arsenal arsenal) {
        List<String> found = new ArrayList<>();
        String who = s.characterClass() == null ? "O personagem" : s.characterClass().label();
        if (s.characterClass() != null) {
            if (s.armor().proficiency() != null && !has(s, s.armor().proficiency())) {
                found.add(who + " não tem proficiência com " + s.armor().proficiency().label().toLowerCase());
            }
            if (s.shield() && !has(s, Proficiency.ESCUDO)) {
                found.add(who + " não tem proficiência com escudos");
            }
        }
        add(found, s.weapons().stream().map(arsenal::findWeapon).filter(w -> w != null).map(w -> weaponRefusal(s, w)).toList());
        add(found, s.spells().stream().map(arsenal::findSpell).filter(x -> x != null).map(x -> spellRefusal(s, level, x)).toList());
        add(found, s.attacks().stream().map(arsenal::findAttack).filter(a -> a != null).map(a -> attackRefusal(s, level, a)).toList());
        if (!s.skills().containsAll(s.expertise())) {
            found.add("Especialização exige proficiência na perícia");
        }
        return found;
    }

    private static void add(List<String> found, List<String> reasons) {
        reasons.stream().filter(r -> r != null).forEach(found::add);
    }

    private static boolean allows(List<String> classes, CharacterSheet s) {
        return s.characterClass() != null && classes.contains(s.characterClass().label());
    }
}
