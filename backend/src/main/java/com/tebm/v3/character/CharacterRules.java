package com.tebm.v3.character;

import com.tebm.v3.compendium.Spell;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.divine.Divinity;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.homebrew.CustomAttack;
import com.tebm.v3.homebrew.CustomPower;
import com.tebm.v3.homebrew.CustomRace;
import com.tebm.v3.homebrew.CustomSubclass;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.ItemArmor;
import com.tebm.v3.item.Pack;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.CastingSheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Valores derivados e limites de uma ficha: Livro do Jogador, capítulos 1, 3, 5 e 10. */
public final class CharacterRules {

    private CharacterRules() {
    }

    public static boolean unarmored(CharacterSheet s) {
        return s.wornArmor() == null;
    }

    /** Artes Marciais e Movimento sem Armadura valem só sem armadura e sem escudo. */
    public static boolean monkInForm(CharacterSheet s) {
        return hasClass(s, CharacterClass.MONGE) && unarmored(s) && !s.shield();
    }

    private static boolean hasClass(CharacterSheet s, CharacterClass type) {
        return s.characterClass() == type || s.otherClasses().stream().anyMatch(c -> c.characterClass() == type);
    }

    /** Defesa sem Armadura não se acumula: vale a da primeira classe que a deu. */
    private static CharacterClass unarmoredDefense(CharacterSheet s) {
        return Stream.concat(Stream.of(s.characterClass()), s.otherClasses().stream().map(ClassLevel::characterClass))
                .filter(c -> c == CharacterClass.BARBARO || c == CharacterClass.MONGE).findFirst().orElse(null);
    }

    public static int martialArtsDie(CharacterSheet s, int total) {
        int level = s.levelIn(CharacterClass.MONGE, total);
        return level >= 17 ? 10 : level >= 11 ? 8 : level >= 5 ? 6 : 4;
    }

    public static boolean isMonkWeapon(Weapon w) {
        return w.id().equals("espada-curta") || (w.isSimple() && !w.ranged() && !w.heavy() && !w.twoHanded());
    }

    /** Pelo nível, mais o Posto Divino. */
    public static int proficiency(CharacterSheet s, int level) {
        return CharacterClass.proficiencyBonus(level) + (s.divine() == null ? 0 : s.divinity().proficiency());
    }

    public static int armorClass(CharacterSheet s, int level) {
        int own = mortalArmorClass(s);
        return s.divine() == null || s.armorClassOverride() != null ? own
                : Math.max(own, s.divinity().armorClass(s.abilities(), proficiency(s, level)) + (s.shield() ? 2 : 0));
    }

    private static int mortalArmorClass(CharacterSheet s) {
        if (s.armorClassOverride() != null) {
            return s.armorClassOverride();
        }
        int dexterity = s.abilities().modifier("DES");
        int base = unarmored(s) ? 10 + dexterity : s.wornArmor().armorClass(dexterity);
        if (unarmoredDefense(s) == CharacterClass.BARBARO && unarmored(s)) {
            base = Math.max(base, 10 + dexterity + s.abilities().modifier("CON"));
        }
        if (Subclass.find(s.characterClass(), s.subclass()) == Subclass.DRACONICA && unarmored(s)) {
            base = Math.max(base, 13 + dexterity);
        }
        if (unarmoredDefense(s) == CharacterClass.MONGE && monkInForm(s)) {
            base = Math.max(base, 10 + dexterity + s.abilities().modifier("SAB"));
        }
        boolean defense = s.fightingStyle() == FightingStyle.DEFESA && !unarmored(s);
        return base + (s.shield() ? 2 : 0) + (defense ? 1 : 0) + s.armorClassBonus();
    }

    public static double speedM(CharacterSheet s, int total) {
        int level = s.levelIn(CharacterClass.MONGE, total);
        double speed = s.speedM();
        ItemArmor armor = s.wornArmor();
        if (monkInForm(s) && level >= 2) {
            speed += level >= 18 ? 9 : level >= 14 ? 7.5 : level >= 10 ? 6 : level >= 6 ? 4.5 : 3;
        }
        if (s.levelIn(CharacterClass.BARBARO, total) >= 5 && (armor == null || armor.type() != Proficiency.ARMADURA_PESADA)) {
            speed += 3;
        }
        boolean dwarf = s.race() == Race.ANAO_DA_COLINA || s.race() == Race.ANAO_DA_MONTANHA;
        if (armor != null && armor.minStrength() > s.abilities().strength() && !dwarf) {
            speed -= 3;
        }
        if (Pack.weightKg(s.inventory(), s.coins()) > Pack.capacityKg(s.abilities().strength(), s.size())) {
            return Math.min(1.5, Math.max(0, speed)); // acima da capacidade só dá para arrastar
        }
        return Math.max(0, speed) + (s.divine() == null ? 0 : s.divinity().speedM());
    }

    public static int attacksPerAction(CharacterSheet s, int level) {
        return s.attacksPerAction() != null ? s.attacksPerAction()
                : Math.max(s.levelIn(Subclass.BRAVURA, level) >= 6 ? 2 : 1, s.classes(level).stream()
                        .mapToInt(c -> c.traits().attacksPerAction(c.level())).max().orElse(1));
    }

    public static int kiMax(CharacterSheet s, int level) {
        int monk = s.levelIn(CharacterClass.MONGE, level);
        return monk >= 2 ? monk : 0;
    }

    public static int skillBonus(CharacterSheet s, int level, Skill skill) {
        int proficiency = proficiency(s, level);
        int times = s.expertise().contains(skill) ? 2 : s.skills().contains(skill) ? 1 : 0;
        int sense = s.divine() != null && (skill == Skill.PERCEPCAO || skill == Skill.INTUICAO) ? s.divinity().battleSense() : 0;
        return s.abilities().modifier(skill.ability()) + times * proficiency + sense;
    }

    /** Magias preparadas por dia; null para quem não prepara. */
    public static Integer preparedLimit(CharacterSheet s, int level) {
        List<Integer> each = s.classes(level).stream().map(c -> switch (c.characterClass()) {
            case CLERIGO, DRUIDA, MAGO -> Math.max(1, c.level() + s.abilities().modifier(c.characterClass().spellAbility()));
            case PALADINO -> c.level() < 2 ? 0 : Math.max(1, c.level() / 2 + s.abilities().modifier("CAR"));
            case PROPRIA -> prepared(c, s.abilities());
            default -> 0;
        }).filter(n -> n > 0).toList();
        return each.isEmpty() ? null : Integer.valueOf(each.stream().mapToInt(i -> i).sum());
    }

    /** A mesma conta do livro: nível inteiro para quem conjura por completo, metade ou um terço para os outros. */
    private static int prepared(ClassLevel c, AbilityScores a) {
        if (c.custom() == null || !c.custom().prepares() || c.highestSpell() == 0) {
            return 0;
        }
        int levels = switch (c.custom().casting()) {
            case HALF -> c.level() / 2;
            case THIRD -> c.level() / 3;
            default -> c.level();
        };
        return Math.max(1, levels + a.modifier(c.custom().spellAbility()));
    }

    private static CustomRace race(CharacterSheet s) {
        return s.race() == Race.OUTRA ? s.forged().race() : null;
    }

    public static boolean has(CharacterSheet s, Proficiency p) {
        boolean dwarven = s.race() == Race.ANAO_DA_MONTANHA && (p == Proficiency.ARMADURA_LEVE || p == Proficiency.ARMADURA_MEDIA);
        return dwarven || s.extraProficiencies().contains(p)
                || (race(s) != null && race(s).proficiencies().contains(p))
                || (s.characterClass() != null && s.traits().proficiencies().contains(p))
                || s.others().stream().anyMatch(c -> c.traits().multiclassProficiencies().contains(p))
                || s.classes(Experience.MAX_LEVEL).stream().anyMatch(c -> {
                    CustomSubclass own = s.forged().subclass(c.label(), c.subclass());
                    return (c.known() != null && c.known().proficiencies().contains(p)) || (own != null && own.proficiencies().contains(p));
                });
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
                || s.traits().weapons().contains(w.id())
                || (race(s) != null && race(s).weapons().contains(w.id()))
                || (w.id().equals("espada-curta") && hasClass(s, CharacterClass.MONGE)) || s.race().weapons().contains(w.id());
        return proficient ? null : s.traits().label() + " não tem proficiência com " + w.name();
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
        if (s.characterClass() == null) {
            return "Quem não tem classe não conjura " + spell.name();
        }
        String reason = null;
        for (ClassLevel c : s.classes(level)) {
            String each = spellRefusal(c, spell);
            if (each == null) {
                return null;
            }
            reason = reason == null || !each.contains("não conjura") ? each : reason;
        }
        return reason;
    }

    /** Em multiclasse, cada classe conhece magias como se fosse a única. */
    private static String spellRefusal(ClassLevel c, Spell spell) {
        String label = c.label();
        if (c.spellAbility() == null) {
            return label + " não conjura " + spell.name();
        }
        if (!spell.classes().isEmpty() && !spell.classes().contains(c.spellList()) && !spell.classes().contains(label)) {
            return spell.name() + " não está na lista de " + (c.spellList() == null ? label : c.spellList());
        }
        int highest = c.highestSpell();
        // Nível 0 é truque: basta a classe já conjurar, e quem conjura desde o 1º nível sempre pode.
        return spell.level() > highest ? spell.name() + " é de " + spell.level() + "º nível; " + label + " de nível "
                + c.level() + (highest == 0 ? " ainda não conjura" : " chega ao " + highest + "º") : null;
    }

    /** Habilidade usada na magia: a da classe que a conhece; na dúvida, a de maior modificador. */
    public static String spellAbility(CharacterSheet s, int level, Spell spell) {
        List<ClassLevel> casters = s.classes(level).stream().filter(c -> c.spellAbility() != null).toList();
        List<ClassLevel> knowing = casters.stream().filter(c -> spell != null && spellRefusal(c, spell) == null).toList();
        return (knowing.isEmpty() ? casters : knowing).stream().map(ClassLevel::spellAbility)
                .max(Comparator.comparingInt(a -> s.abilities().modifier(a))).orElse(null);
    }

    /** Espaços de magia: tabela da classe única ou a de conjurador multiclasse, com Magia de Pacto somada à parte. */
    public static CastingSheet casting(CharacterSheet s, int level) {
        List<ClassLevel> all = s.classes(level);
        int[] slots = new int[9];
        int pactLevel = 0;
        int pactSlots = 0;
        List<ClassLevel> casters = all.stream().filter(c -> !c.traits().pact() && c.highestSpell() > 0).toList();
        if (casters.size() == 1) {
            slots = casters.getFirst().slots();
        } else if (casters.size() > 1) {
            int levels = casters.stream().mapToInt(ClassLevel::casterLevels).sum();
            slots = CharacterClass.fullCasterSlots(levels);
        }
        for (ClassLevel c : all) {
            if (c.traits().pact() && c.level() > 0) {
                pactLevel = c.highestSpell();
                pactSlots = c.slots()[pactLevel - 1];
                slots[pactLevel - 1] += pactSlots;
            }
        }
        return new CastingSheet(Arrays.stream(slots).boxed().toList(), spellAbility(s, level, null), pactLevel, pactSlots, 0);
    }

    /** Ex.: 3d8 + 2d10. */
    public static String hitDice(CharacterSheet s, int level) {
        return s.characterClass() == null ? level + "d8" : String.join(" + ", s.classes(level).stream()
                .map(c -> c.level() + "d" + c.traits().hitDie()).toList());
    }

    public static String classLabel(CharacterSheet s, int level) {
        return s.characterClass() == null ? "Nível " + level : String.join(" / ", s.classes(level).stream()
                .map(c -> c.label() + " " + c.level()).toList());
    }

    public static String powerRefusal(CharacterSheet s, int level, CustomPower p) {
        if (!p.classes().isEmpty() && !allows(p.classes(), s)) {
            return p.name() + " é só para " + String.join(", ", p.classes());
        }
        return level < p.minLevel() ? p.name() + " exige o " + p.minLevel() + "º nível" : null;
    }

    /** Tudo que impede salvar a ficha. */
    static List<String> violations(CharacterSheet s, int level, Arsenal arsenal) {
        List<String> found = new ArrayList<>();
        if (s.characterClass() == CharacterClass.PROPRIA || s.otherClasses().stream().anyMatch(c -> c.characterClass() == CharacterClass.PROPRIA)) {
            if (s.forged().characterClass() == null) {
                return List.of("Escolha qual classe criada o personagem segue");
            }
        }
        CharacterSheet worn = s.outfitted(level);
        if (!s.otherClasses().isEmpty()) {
            List<CharacterClass> types = new ArrayList<>(s.otherClasses().stream().map(ClassLevel::characterClass).toList());
            types.add(s.characterClass());
            if (s.characterClass() == null) {
                return List.of("Escolha a classe principal antes das outras");
            }
            if (types.stream().distinct().count() < types.size()) {
                return List.of("Cada classe aparece uma vez só");
            }
            if (s.classes(level).getFirst().level() < 1) {
                return List.of("Os níveis das outras classes passam do nível do personagem");
            }
            add(found, s.classes(level).stream().map(c -> c.traits().multiclassRefusal(s.abilities())).toList());
        }
        String who = s.characterClass() == null ? "O personagem" : s.traits().label();
        if (s.characterClass() != null) {
            ItemArmor armor = worn.wornArmor();
            if (armor != null && !has(s, armor.type())) {
                found.add(who + " não tem proficiência com " + armor.type().label().toLowerCase());
            }
            if (worn.shield() && !has(s, Proficiency.ESCUDO)) {
                found.add(who + " não tem proficiência com escudos");
            }
        }
        add(found, worn.weapons().stream().map(arsenal::findWeapon).filter(w -> w != null).map(w -> weaponRefusal(s, w)).toList());
        add(found, s.spells().stream().map(arsenal::findSpell).filter(x -> x != null).map(x -> spellRefusal(s, level, x)).toList());
        add(found, s.attacks().stream().map(arsenal::findAttack).filter(a -> a != null).map(a -> attackRefusal(s, level, a)).toList());
        add(found, s.powers().stream().map(arsenal::findPower).filter(p -> p != null).map(p -> powerRefusal(s, level, p)).toList());
        if (s.divine() != null) {
            List.of("FOR", "DES", "CON", "INT", "SAB", "CAR").stream().filter(a -> s.abilities().score(a) < Divinity.MIN_ABILITY)
                    .findFirst().ifPresent(a -> found.add("Um ser divino tem pelo menos " + Divinity.MIN_ABILITY + " em cada habilidade; "
                            + a + " está com " + s.abilities().score(a)));
        }
        if (!s.skills().containsAll(s.expertise())) {
            found.add("Especialização exige proficiência na perícia");
        }
        List<InventoryEntry> dressed = s.inventory().stream().filter(InventoryEntry::equipped).toList();
        if (dressed.stream().filter(e -> e.item().armor() != null).count() > 1) {
            found.add("Só dá para vestir uma armadura por vez");
        }
        if (dressed.stream().filter(e -> e.item().shield()).count() > 1) {
            found.add("Só dá para usar um escudo por vez");
        }
        if (attuned(s) > Pack.ATTUNEMENT_LIMIT) {
            found.add("Ninguém se sintoniza com mais de " + Pack.ATTUNEMENT_LIMIT + " itens");
        }
        return found;
    }

    private static int attuned(CharacterSheet s) {
        return (int) s.inventory().stream().filter(e -> e.attuned() && e.item().attunement()).count();
    }

    /** O que a mochila pesa e o que cada item permite agora. s é a ficha como o jogador a escreveu. */
    static Pack pack(CharacterSheet s, int level, Arsenal arsenal) {
        CharacterSheet worn = s.outfitted(level);
        int attuned = attuned(s);
        double weight = Pack.weightKg(s.inventory(), s.coins());
        double capacity = Pack.capacityKg(worn.abilities().strength(), s.size());
        return new Pack(weight, capacity, weight > capacity, attuned, Pack.ATTUNEMENT_LIMIT, s.inventory().stream().map(e -> new Pack.Status(
                e.key(), e.active(), e.item().equippable(), e.equipped() ? null : equipRefusal(s, e, arsenal),
                e.attuned() || attuned < Pack.ATTUNEMENT_LIMIT ? null : "Já são " + Pack.ATTUNEMENT_LIMIT + " itens sintonizados")).toList());
    }

    private static String equipRefusal(CharacterSheet s, InventoryEntry entry, Arsenal arsenal) {
        Item item = entry.item();
        if (!item.equippable()) {
            return item.name() + " não é de equipar";
        }
        List<Item> dressed = s.inventory().stream().filter(InventoryEntry::equipped).map(InventoryEntry::item).toList();
        if (item.armor() != null) {
            if (s.characterClass() != null && !has(s, item.armor().type())) {
                return s.traits().label() + " não tem proficiência com " + item.armor().type().label().toLowerCase();
            }
            Item other = dressed.stream().filter(i -> i.armor() != null).findFirst().orElse(null);
            return other == null ? null : "Tire antes: " + other.name();
        }
        if (item.shield()) {
            if (s.characterClass() != null && !has(s, Proficiency.ESCUDO)) {
                return s.traits().label() + " não tem proficiência com escudos";
            }
            Item other = dressed.stream().filter(Item::shield).findFirst().orElse(null);
            return other == null ? null : "Tire antes: " + other.name();
        }
        Weapon weapon = item.weaponId() == null ? null : arsenal.findWeapon(item.weaponId());
        return weapon == null ? null : weaponRefusal(s, weapon);
    }

    private static void add(List<String> found, List<String> reasons) {
        reasons.stream().filter(r -> r != null).forEach(found::add);
    }

    private static boolean allows(List<String> classes, CharacterSheet s) {
        return s.characterClass() != null && (classes.contains(s.traits().label())
                || s.others().stream().anyMatch(c -> classes.contains(c.label())));
    }
}
