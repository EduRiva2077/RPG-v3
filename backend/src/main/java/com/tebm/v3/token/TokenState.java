package com.tebm.v3.token;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tudo que muda em um token durante o jogo; é o que a Crônica guarda para desfazer. */
public record TokenState(
        UUID id, double x, double y, int hitPoints, double movementUsedM, double extraMovementM, Stance stance,
        Set<Condition> conditions, List<Integer> slotsUsed, int deathSuccesses, int deathFailures,
        String concentration, Integer concentrationDc, int temporaryHitPoints, int kiUsed, TurnUse turnUse,
        int exhaustion, Map<String, Integer> resourcesUsed, List<ActiveEffect> effects
) {
}
