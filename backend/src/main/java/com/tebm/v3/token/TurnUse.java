package com.tebm.v3.token;

import java.util.HashSet;
import java.util.Set;

/**
 * O que o personagem já gastou no turno. action é null enquanto a ação está livre; depois é ATTACK, o id da
 * magia conjurada ou OTHER. light, monk e weapon descrevem o último ataque da ação de Ataque. once guarda os
 * acréscimos de dano que só valem uma vez por turno (Ataque Furtivo, Golpe Divino).
 */
public record TurnUse(String action, int attacksLeft, boolean bonusUsed, int flurryLeft, boolean reactionUsed,
                      boolean light, boolean monk, String weapon, Set<String> once) {

    public static final String ATTACK = "ATTACK";
    public static final String OTHER = "OTHER";
    public static final TurnUse FRESH = new TurnUse(null, 0, false, 0, false, false, false, null, Set.of());

    public TurnUse {
        once = once == null ? Set.of() : Set.copyOf(once);
    }

    public TurnUse withOnce(Set<String> more) {
        Set<String> all = new HashSet<>(once);
        all.addAll(more);
        return new TurnUse(action, attacksLeft, bonusUsed, flurryLeft, reactionUsed, light, monk, weapon, all);
    }

    public TurnUse withAction(String action) {
        return new TurnUse(action, 0, bonusUsed, flurryLeft, reactionUsed, light, monk, weapon, once);
    }

    public TurnUse withAttack(int attacksLeft, boolean light, boolean monk, String weapon) {
        return new TurnUse(ATTACK, attacksLeft, bonusUsed, flurryLeft, reactionUsed, light, monk, weapon, once);
    }

    public TurnUse withBonus(int flurryLeft) {
        return new TurnUse(action, attacksLeft, true, flurryLeft, reactionUsed, light, monk, weapon, once);
    }

    public TurnUse withReaction() {
        return new TurnUse(action, attacksLeft, bonusUsed, flurryLeft, true, light, monk, weapon, once);
    }
}
