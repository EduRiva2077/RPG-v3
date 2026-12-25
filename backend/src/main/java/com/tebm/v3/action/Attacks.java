package com.tebm.v3.action;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.character.CharacterRepository;
import com.tebm.v3.character.CharacterRules;
import com.tebm.v3.character.CharacterSheet;
import com.tebm.v3.character.FightingStyle;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.compendium.Weapon;
import com.tebm.v3.homebrew.Arsenal;
import com.tebm.v3.homebrew.CustomAttack;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenKind;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Monta os ataques de quem age: os do bloco de estatísticas, os das armas e os da classe. */
@Component
public class Attacks {

    private static final Pattern DICE = Pattern.compile("(\\d+)d(\\d+)");
    private static final String OFF_HAND_HINT = "Precisa de uma arma leve em cada mão";

    private final Arsenal arsenal;
    private final CharacterRepository characters;

    Attacks(Arsenal arsenal, CharacterRepository characters) {
        this.arsenal = arsenal;
        this.characters = characters;
    }

    /** null para tokens sem ficha persistente. */
    PlayerCharacter characterOf(Token token) {
        return token.getCharacterId() == null ? null : characters.findById(token.getCharacterId()).orElse(null);
    }

    List<AttackOption> of(Token token) {
        PlayerCharacter character = characterOf(token);
        return character != null ? of(character) : ofCreature(token);
    }

    private List<AttackOption> ofCreature(Token token) {
        List<AttackOption> options = new ArrayList<>(token.getAttacks().stream().map(a -> AttackOption.plain(raised(a, token))).toList());
        int strength = token.getAbilities().modifier("FOR");
        int dexterity = token.getAbilities().modifier("DES");
        for (String id : token.getWeapons()) {
            Weapon w = arsenal.findWeapon(id);
            if (w != null) {
                int modifier = w.finesse() ? Math.max(strength, dexterity) : w.ranged() ? dexterity : strength;
                boolean strong = !w.ranged() && modifier == strength;
                options.add(weapon(w, w.name(), w.dice(), modifier + token.getProficiencyBonus(), modifier, Economy.ACTION, false, null,
                        strong));
                if (w.versatileDice() != null) {
                    options.add(weapon(w, w.name() + " (duas mãos)", w.versatileDice(), modifier + token.getProficiencyBonus(),
                            modifier, Economy.ACTION, false, null, strong));
                }
            }
        }
        if (token.getKind() == TokenKind.PLAYER || options.isEmpty()) {
            options.add(AttackOption.plain(new Attack("Ataque desarmado", 1.5, null, null,
                    strength + token.getProficiencyBonus(), null, Math.max(0, 1 + strength), "concussão")));
        }
        return options;
    }

    /** O bônus do livro já traz a proficiência da criatura; falta a divina. */
    private static Attack raised(Attack a, Token token) {
        return token.divinity() == null ? a : new Attack(a.name(), a.reachM(), a.rangeM(), a.longRangeM(),
                a.attackBonus() + token.divinity().proficiency(), a.dice(), a.damageBonus(), a.damageType());
    }

    public List<AttackOption> of(PlayerCharacter character) {
        CharacterSheet s = character.getSheet();
        int level = character.getLevel();
        AbilityScores abilities = s.abilities();
        int proficiency = CharacterRules.proficiency(s, level);
        int strength = abilities.modifier("FOR");
        int dexterity = abilities.modifier("DES");
        boolean monk = CharacterRules.monkInForm(s);
        String martialDie = "1d" + CharacterRules.martialArtsDie(s, level);

        List<AttackOption> main = new ArrayList<>();
        List<AttackOption> bonus = new ArrayList<>();
        for (String id : s.weapons()) {
            Weapon w = arsenal.findWeapon(id);
            if (w == null) {
                continue;
            }
            boolean monkWeapon = monk && CharacterRules.isMonkWeapon(w);
            int modifier = w.finesse() || monkWeapon ? Math.max(strength, dexterity) : w.ranged() ? dexterity : strength;
            int hit = modifier + proficiency + (s.fightingStyle() == FightingStyle.ARQUEARIA && w.ranged() ? 2 : 0);
            boolean strong = !w.ranged() && modifier == strength;
            boolean dueling = s.fightingStyle() == FightingStyle.DUELISMO && !w.ranged() && !w.twoHanded();
            String refusal = CharacterRules.weaponRefusal(s, w);
            String hands = w.twoHanded() && s.shield() ? w.name() + " usa as duas mãos: guarde o escudo" : null;
            main.add(weapon(w, w.name(), monkWeapon ? better(w.dice(), martialDie) : w.dice(), hit, modifier + (dueling ? 2 : 0),
                    Economy.ACTION, monkWeapon, refusal != null ? refusal : hands, strong));
            if (w.versatileDice() != null && !s.shield()) {
                main.add(weapon(w, w.name() + " (duas mãos)", monkWeapon ? better(w.versatileDice(), martialDie) : w.versatileDice(),
                        hit, modifier, Economy.ACTION, monkWeapon, refusal, strong));
            }
            if (w.light() && !w.ranged()) {
                boolean style = s.fightingStyle() == FightingStyle.COMBATE_COM_DUAS_ARMAS;
                AttackOption offHand = weapon(w, w.name() + " (segunda arma)", w.dice(), hit, style ? modifier : Math.min(0, modifier),
                        Economy.OFF_HAND, false, refusal != null ? refusal : s.shield() ? "O escudo ocupa a outra mão" : null, strong);
                bonus.add(offHand);
            }
        }
        for (String id : s.attacks()) {
            CustomAttack a = arsenal.findAttack(id);
            if (a != null) {
                (a.economy() == Economy.BONUS ? bonus : main).add(custom(s, level, a, proficiency));
            }
        }
        int fist = monk ? Math.max(strength, dexterity) : strength;
        Attack unarmed = new Attack("Ataque desarmado", 1.5, null, null, fist + proficiency, monk ? martialDie : null,
                monk ? fist : Math.max(0, 1 + strength), "concussão");
        int monkLevel = s.levelIn(CharacterClass.MONGE, level);
        boolean strongFist = fist == strength;
        boolean magicFist = monkLevel >= 6; // Golpes de Chi
        main.add(new AttackOption(unarmed, Economy.ACTION, null, false, monk, false, false, false, null, strongFist, true, magicFist));
        if (monk) {
            bonus.add(new AttackOption(renamed(unarmed, "Golpe extra (Artes Marciais)"), Economy.MARTIAL_ARTS, null, false, true,
                    false, false, false, null, strongFist, true, magicFist));
            if (monkLevel >= 2) {
                bonus.add(new AttackOption(renamed(unarmed, "Rajada de Golpes"), Economy.FLURRY, null, false, true, false, false,
                        false, "1 ponto de chi, dois golpes", strongFist, true, magicFist));
            }
        }
        main.addAll(bonus);
        return main;
    }

    private static AttackOption custom(CharacterSheet s, int level, CustomAttack a, int proficiency) {
        int modifier = a.ability() == null ? 0 : s.abilities().modifier(a.ability());
        Attack attack = new Attack(a.name(), a.reachM(), a.rangeM(), a.longRangeM(),
                modifier + (a.proficient() ? proficiency : 0) + a.attackBonus(), a.dice(),
                a.damageBonus() + (a.addsAbilityToDamage() ? modifier : 0), a.damageType());
        return new AttackOption(attack, a.economy(), CharacterRules.attackRefusal(s, level, a), false, false, false, false, false,
                a.description(), "FOR".equals(a.ability()) && a.reachM() != null, false, true);
    }

    private static AttackOption weapon(Weapon w, String name, String dice, int hit, int damage, Economy economy, boolean monk,
                                       String blocked, boolean strength) {
        boolean flat = !dice.contains("d"); // a zarabatana causa 1 de dano
        String all = flat ? w.extraDice() : w.extraDice() == null ? dice : dice + " + " + w.extraDice();
        Attack attack = new Attack(name, w.reachM(), w.rangeM(), w.longRangeM(), hit + w.magicBonus(), all,
                damage + w.magicBonus() + (flat ? Integer.parseInt(dice) : 0), w.damageType());
        return new AttackOption(attack, economy, blocked, w.light() && !w.ranged(), monk, w.finesse() || w.ranged(), w.heavy(),
                w.loading(), economy == Economy.OFF_HAND ? OFF_HAND_HINT : null, strength, true,
                w.magicBonus() > 0 || w.extraDice() != null);
    }

    private static Attack renamed(Attack a, String name) {
        return new Attack(name, a.reachM(), a.rangeM(), a.longRangeM(), a.attackBonus(), a.dice(), a.damageBonus(), a.damageType());
    }

    /** O dado de artes marciais substitui o da arma quando é melhor. */
    private static String better(String a, String b) {
        return average(b) > average(a) ? b : a;
    }

    private static double average(String dice) {
        Matcher m = DICE.matcher(dice);
        return m.matches() ? Integer.parseInt(m.group(1)) * (Integer.parseInt(m.group(2)) + 1) / 2.0 : 1;
    }
}
