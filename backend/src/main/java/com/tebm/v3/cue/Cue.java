package com.tebm.v3.cue;

import com.tebm.v3.action.ActionDtos.Area;

import java.util.List;
import java.util.UUID;

/**
 * O último golpe, magia ou poder, para as telas encenarem. Não altera a mesa: as consequências já estão nos tokens.
 * actorId é null quando os jogadores não podem ver quem agiu.
 */
public record Cue(UUID id, Kind kind, UUID actorId, String damageType, boolean healing, Area area, List<Target> targets) {

    public enum Kind { MELEE, RANGED, SPELL, POWER }

    /** AFFECTED: foi alvo sem dano nem cura, como em bênçãos e maldições. */
    public enum Outcome { HIT, CRITICAL, MISS, SAVED, HEALED, AFFECTED }

    public record Target(UUID tokenId, Outcome outcome) {
    }

    public static Cue of(Kind kind, UUID actorId, String damageType, boolean healing, Area area, List<Target> targets) {
        return new Cue(UUID.randomUUID(), kind, actorId, damageType, healing, area, List.copyOf(targets));
    }
}
