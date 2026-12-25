package com.tebm.v3.compendium;

import com.tebm.v3.token.Defenses;
import com.tebm.v3.token.AbilityScores;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.CreatureSize;

import java.util.List;
import java.util.Map;

/** Bloco de estatísticas do Manual dos Monstros. */
public record Monster(
        String id, String name, String subtitle, CreatureSize size, int armorClass, int hitPoints, double speedM,
        String speed, AbilityScores abilities, String challenge, int experience, int proficiencyBonus, Map<String, Integer> saves,
        List<Attack> attacks, Defenses defenses, String details, int page
) {
}
