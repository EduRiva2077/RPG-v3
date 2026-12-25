package com.tebm.v3.action;

import com.tebm.v3.power.Power;
import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.character.CharacterRules;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TurnUse;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Ação, ação bônus e reação de um personagem com ficha: Livro do Jogador, capítulo 9. Fora de combate e para
 * criaturas sem ficha não há cobrança; o Mestre controla.
 */
final class TurnBudget {

    private final Token token;
    private final PlayerCharacter character;
    private final boolean charged;
    private final boolean ownTurn;
    private final TurnUse use;

    TurnBudget(Scene scene, Token token, PlayerCharacter character) {
        this.token = token;
        this.character = character;
        this.charged = character != null && scene.inCombat();
        this.ownTurn = token.getId().equals(scene.getActiveTokenId());
        this.use = token.getTurnUse();
    }

    int attacksPerAction() {
        return character == null ? 1 : CharacterRules.attacksPerAction(character.getSheet(), character.getLevel());
    }

    int kiMax() {
        return character == null ? 0 : CharacterRules.kiMax(character.getSheet(), character.getLevel());
    }

    private int ki() {
        return kiMax() - token.getKiUsed();
    }

    boolean charged() {
        return charged;
    }

    /** null quando o ataque cabe no turno. */
    String refusal(AttackOption o) {
        if (o.blocked() != null) {
            return o.blocked();
        }
        if (granted() && (o.economy() == Economy.ACTION || o.economy() == Economy.BONUS || o.economy() == Economy.MARTIAL_ARTS)) {
            return null;
        }
        if (!charged) {
            return o.economy() == Economy.FLURRY && ki() < 1 ? "Sem pontos de chi" : null;
        }
        if (!ownTurn) {
            return o.economy() != Economy.ACTION ? "Só no próprio turno" : use.reactionUsed() ? "A reação já foi usada" : null;
        }
        boolean attacking = TurnUse.ATTACK.equals(use.action());
        return switch (o.economy()) {
            case ACTION -> use.action() == null ? null
                    : !attacking ? "A ação deste turno já foi usada"
                    : use.attacksLeft() < 1 ? attacksPerAction() == 1 ? "O ataque deste turno já foi feito"
                            : "Os " + attacksPerAction() + " ataques deste turno já foram feitos"
                    : o.loading() && o.attack().name().equals(use.weapon()) ? "Recarga: um disparo por ação" : null;
            case BONUS -> bonusRefusal();
            case MARTIAL_ARTS -> !attacking || !use.monk() ? "Depois de atacar desarmado ou com arma de monge" : bonusRefusal();
            case FLURRY -> use.flurryLeft() > 0 ? null
                    : !attacking ? "Depois da ação de Ataque" : bonusRefusal() != null ? bonusRefusal()
                    : ki() < 1 ? "Sem pontos de chi" : null;
            case OFF_HAND -> !attacking || !use.light() ? "Depois de atacar com uma arma leve" : bonusRefusal();
        };
    }

    /** Ação divina comprada e ainda não usada. */
    private boolean granted() {
        return charged && use.granted();
    }

    private boolean spendGrant() {
        if (granted()) {
            token.setTurnUse(use.granting(false));
            return true;
        }
        return false;
    }

    private String bonusRefusal() {
        return use.bonusUsed() ? "A ação bônus já foi usada" : null;
    }

    void spend(AttackOption o) {
        boolean startsFlurry = o.economy() == Economy.FLURRY && (!charged || use.flurryLeft() == 0);
        if (startsFlurry) {
            token.spendKi();
        }
        if (!charged || (o.economy() != Economy.FLURRY && o.economy() != Economy.OFF_HAND && spendGrant())) {
            return;
        }
        if (!ownTurn) {
            token.setTurnUse(use.withReaction());
            return;
        }
        token.setTurnUse(switch (o.economy()) {
            case ACTION -> use.withAttack((use.action() == null ? attacksPerAction() : use.attacksLeft()) - 1,
                    o.light() || (TurnUse.ATTACK.equals(use.action()) && use.light()),
                    o.monk() || (TurnUse.ATTACK.equals(use.action()) && use.monk()), o.attack().name());
            case FLURRY -> use.withBonus(startsFlurry ? 1 : 0);
            default -> use.withBonus(0);
        });
    }

    String refusal(Power.Cost cost) {
        if (!charged || cost == Power.Cost.FREE || (granted() && cost != Power.Cost.REACTION)) {
            return null;
        }
        if (cost == Power.Cost.REACTION) {
            return use.reactionUsed() ? "A reação já foi usada" : null;
        }
        return !ownTurn ? "Não é o turno de " + token.getName() : cost == Power.Cost.BONUS ? bonusRefusal()
                : use.action() != null ? "A ação deste turno já foi usada" : null;
    }

    void spend(Power.Cost cost) {
        if (charged && cost != Power.Cost.FREE && (cost == Power.Cost.REACTION || !spendGrant())) {
            token.setTurnUse(cost == Power.Cost.REACTION ? use.withReaction() : cost == Power.Cost.BONUS ? use.withBonus(0)
                    : use.withAction(TurnUse.OTHER));
        }
    }

    boolean ownTurn() {
        return ownTurn;
    }

    /** Magias com vários raios repetem a jogada de ataque: a mesma magia não cobra outra ação. */
    String refusal(Spell spell) {
        if (!charged || granted() || continues(spell)) {
            return null;
        }
        return switch (cost(spell)) {
            case "BONUS" -> !ownTurn ? "Só no próprio turno" : bonusRefusal();
            case "REACTION" -> use.reactionUsed() ? "A reação já foi usada" : null;
            default -> !ownTurn ? "Não é o turno de " + token.getName()
                    : use.action() != null ? "A ação deste turno já foi usada" : null;
        };
    }

    void spend(Spell spell) {
        if (!charged || spendGrant() || continues(spell)) {
            return;
        }
        token.setTurnUse(switch (cost(spell)) {
            case "BONUS" -> use.withBonus(0);
            case "REACTION" -> use.withReaction();
            default -> use.withAction(spell.id());
        });
    }

    private boolean continues(Spell spell) {
        return spell.attackRoll() && spell.id().equals(use.action());
    }

    private static String cost(Spell spell) {
        String time = Normalizer.normalize(spell.castingTime(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return time.contains("bonus") ? "BONUS" : time.contains("reacao") ? "REACTION" : "ACTION";
    }

    /**
     * Disparada, Esquivar e Desengajar. A Ação Ardilosa do ladino usa a ação bônus; o monge pode pagar 1 chi
     * para isso quando a ação já foi gasta.
     */
    String refusalForManeuver(boolean dodge) {
        if (!charged || granted()) {
            return null;
        }
        if (!ownTurn) {
            return "Não é o turno de " + token.getName();
        }
        return use.action() == null || cunning(dodge) || stepOfTheWind() ? null : "A ação deste turno já foi usada";
    }

    void spendManeuver(boolean dodge) {
        if (!charged || spendGrant()) {
            return;
        }
        if (cunning(dodge)) {
            token.setTurnUse(use.withBonus(0));
        } else if (use.action() == null) {
            token.setTurnUse(use.withAction(TurnUse.OTHER));
        } else {
            token.spendKi();
            token.setTurnUse(use.withBonus(0));
        }
    }

    private boolean cunning(boolean dodge) {
        return !dodge && !use.bonusUsed() && character.getSheet().levelIn(CharacterClass.LADINO, character.getLevel()) >= 2;
    }

    private boolean stepOfTheWind() {
        return !use.bonusUsed() && ki() > 0;
    }
}
