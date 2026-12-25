package com.tebm.v3.divine;

import com.tebm.v3.token.AbilityScores;

/** Resumo do Posto Divino para a ficha; extraConcentrations null é sem limite. */
public record DivineTraits(int rank, String title, int proficiency, double speedM, int regeneration, int actions, Integer auraDc,
                           Double auraRadiusM, int talentLimit, int abilityPoints, Integer extraConcentrations) {

    /** proficiency é o bônus total. null para mortais. */
    public static DivineTraits of(Divinity d, AbilityScores abilities, int proficiency) {
        return d == null ? null : new DivineTraits(d.rank(), d.title(), d.proficiency(), d.speedM(), d.regeneration(abilities),
                d.actions(), d.rank() == 0 ? null : Integer.valueOf(d.auraDc(abilities, proficiency)),
                d.rank() == 0 ? null : Double.valueOf(d.auraRadiusM()), d.talentLimit(), d.abilityPoints(), d.extraConcentrations());
    }
}
