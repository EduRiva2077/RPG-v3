package com.tebm.v3.token;

/**
 * O que o personagem já gastou no turno. action é null enquanto a ação está livre; depois é ATTACK, o id da
 * magia conjurada ou OTHER. light, monk e weapon descrevem o último ataque da ação de Ataque.
 */
public record TurnUse(String action, int attacksLeft, boolean bonusUsed, int flurryLeft, boolean reactionUsed,
                      boolean light, boolean monk, String weapon) {

    public static final String ATTACK = "ATTACK";
    public static final String OTHER = "OTHER";
    public static final TurnUse FRESH = new TurnUse(null, 0, false, 0, false, false, false, null);

    public TurnUse withAction(String action) {
        return new TurnUse(action, 0, bonusUsed, flurryLeft, reactionUsed, light, monk, weapon);
    }

    public TurnUse withAttack(int attacksLeft, boolean light, boolean monk, String weapon) {
        return new TurnUse(ATTACK, attacksLeft, bonusUsed, flurryLeft, reactionUsed, light, monk, weapon);
    }

    public TurnUse withBonus(int flurryLeft) {
        return new TurnUse(action, attacksLeft, true, flurryLeft, reactionUsed, light, monk, weapon);
    }

    public TurnUse withReaction() {
        return new TurnUse(action, attacksLeft, bonusUsed, flurryLeft, true, light, monk, weapon);
    }
}
