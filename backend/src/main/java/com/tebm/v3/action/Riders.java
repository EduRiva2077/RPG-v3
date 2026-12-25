package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.RollMode;
import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.character.CharacterSheet;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.character.Race;
import com.tebm.v3.character.Subclass;
import com.tebm.v3.power.ClassPowers;
import com.tebm.v3.power.Pool;
import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.Token;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dados que se somam ao dano de um ataque que acertou: Livro do Jogador, capítulo 3. */
final class Riders {

    static final String SNEAK = "furtivo";
    static final String SMITE = "destruicao-";
    private static final Pattern FIRST_DIE = Pattern.compile("d(\\d+)");

    /**
     * @param optional o Mestre marca se usa; os outros sempre entram
     * @param once     só uma vez por turno
     * @param pool     reserva gasta ao usar, ou null
     * @param slot     nível do espaço de magia gasto, ou 0
     */
    record Rider(String id, String label, String dice, String type, boolean optional, boolean selected, boolean once, String pool,
                 int slot) {
    }

    private Riders() {
    }

    static List<Rider> of(PlayerCharacter character, Token attacker, Token target, AttackOption option, boolean melee,
                          RollMode mode, boolean flanked, boolean critical) {
        List<Rider> riders = new ArrayList<>();
        String type = option.attack().damageType();
        for (ActiveEffect e : attacker.getEffects()) {
            if (e.extraDice() != null && AttackRules.applies(e, option, melee)) {
                riders.add(new Rider("efeito-" + e.id(), e.name(), e.extraDice(), type, false, true, false, null, 0));
            }
        }
        if (attacker.divinity() != null && attacker.divinity().has("poderio-divino")) {
            boolean greatest = attacker.divinity().effortless();
            riders.add(new Rider("poderio", "Poderio Divino", greatest ? "3d10" : "2d8", attacker.divinity().damageType(), !greatest, true, false,
                    null, 0));
        }
        int rogue = character != null ? character.getSheet().levelIn(CharacterClass.LADINO, character.getLevel())
                : attacker.getCharacterClass() == CharacterClass.LADINO ? attacker.getLevel() : 0;
        if (rogue > 0 && option.precise() && mode != RollMode.DISADVANTAGE && (mode == RollMode.ADVANTAGE || flanked)) {
            riders.add(new Rider(SNEAK, "Ataque Furtivo", (rogue + 1) / 2 + "d6", type, true, true, true, null, 0));
        }
        if (character == null || !option.weapon()) {
            return riders;
        }
        CharacterSheet s = character.getSheet();
        int level = character.getLevel();
        if (critical && melee) {
            int barbarian = s.levelIn(CharacterClass.BARBARO, level);
            int dice = (barbarian >= 17 ? 3 : barbarian >= 13 ? 2 : barbarian >= 9 ? 1 : 0) + (s.race() == Race.MEIO_ORC ? 1 : 0);
            Matcher die = FIRST_DIE.matcher(option.attack().dice() == null ? "" : option.attack().dice());
            if (dice > 0 && die.find()) {
                // Não dobra: já é o acréscimo do próprio crítico.
                riders.add(new Rider("brutal", "Crítico Brutal", dice + "d" + die.group(1), type, false, true, false, null, 0));
            }
        }
        int paladin = s.levelIn(CharacterClass.PALADINO, level);
        if (melee && paladin >= 11) {
            riders.add(new Rider("destruicao-aprimorada", "Destruição Divina Aprimorada", "1d8", "radiante", false, true, false, null, 0));
        }
        if (melee && paladin >= 2) {
            boolean unholy = target.getSubtitle() != null && target.getSubtitle().toLowerCase().matches(".*(morto-vivo|corruptor|demônio|diabo).*");
            for (int slot = 1; slot <= 9; slot++) {
                if (attacker.slotsUsed(slot) < attacker.slotsMax(slot)) {
                    int dice = Math.min(5, slot + 1) + (unholy ? 1 : 0);
                    riders.add(new Rider(SMITE + slot, "Destruição Divina (espaço de " + slot + "º)", dice + "d8", "radiante", true,
                            false, false, null, slot));
                }
            }
        }
        int cleric = s.levelIn(CharacterClass.CLERIGO, level);
        String blow = cleric < 8 ? null : s.levelIn(Subclass.VIDA, level) > 0 ? "radiante" : s.levelIn(Subclass.GUERRA, level) > 0 ? type
                : s.levelIn(Subclass.ENGANACAO, level) > 0 ? "veneno" : s.levelIn(Subclass.TEMPESTADE, level) > 0 ? "trovejante"
                : s.levelIn(Subclass.NATUREZA, level) > 0 ? "frio" : null;
        if (blow != null) {
            riders.add(new Rider("golpe-divino", "Golpe Divino", (cleric >= 14 ? 2 : 1) + "d8", blow, true, true, true, null, 0));
        }
        if (s.levelIn(Subclass.CACADOR, level) >= 3 && target.getHitPoints() < target.getMaxHitPoints()) {
            riders.add(new Rider("colosso", "Assassino de Colossos", "1d8", type, true, false, true, null, 0));
        }
        int master = s.levelIn(Subclass.MESTRE_DE_BATALHA, level);
        if (master >= 3) {
            Pool pool = ClassPowers.superiority(master);
            if (attacker.resourceUsed(pool.id()) < pool.max()) {
                riders.add(new Rider("manobra", "Manobra", "1d" + ClassPowers.superiorityDie(master), type, true, false, false, pool.id(), 0));
            }
        }
        return riders;
    }

    /** Menor d20 natural que é crítico. */
    static int criticalFrom(PlayerCharacter character, AttackOption option) {
        int champion = character == null || !option.weapon() ? 0
                : character.getSheet().levelIn(Subclass.CAMPEAO, character.getLevel());
        return champion >= 15 ? 18 : champion >= 3 ? 19 : 20;
    }
}
