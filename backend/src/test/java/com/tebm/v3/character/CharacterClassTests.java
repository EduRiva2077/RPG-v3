package com.tebm.v3.character;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CharacterClassTests {

    @Test
    void spellSlotsFollowTheClassTables() {
        assertThat(CharacterClass.MAGO.slots(5)).startsWith(4, 3, 2, 0);
        assertThat(CharacterClass.CLERIGO.slots(20)).containsExactly(4, 3, 3, 3, 3, 2, 2, 1, 1);
        assertThat(CharacterClass.PALADINO.slots(1)).containsOnly(0);
        assertThat(CharacterClass.PALADINO.slots(5)).startsWith(4, 2, 0);
        assertThat(CharacterClass.PATRULHEIRO.slots(20)).startsWith(4, 3, 3, 3, 2, 0);
        assertThat(CharacterClass.BRUXO.slots(1)).startsWith(1, 0);
        assertThat(CharacterClass.BRUXO.slots(5)).startsWith(0, 0, 2, 0);
        assertThat(CharacterClass.BRUXO.slots(17)).startsWith(0, 0, 0, 0, 4, 0);
        assertThat(CharacterClass.GUERREIRO.slots(20)).containsOnly(0);
    }

    @Test
    void proficiencyBonusGrowsEveryFourLevels() {
        assertThat(CharacterClass.proficiencyBonus(1)).isEqualTo(2);
        assertThat(CharacterClass.proficiencyBonus(4)).isEqualTo(2);
        assertThat(CharacterClass.proficiencyBonus(5)).isEqualTo(3);
        assertThat(CharacterClass.proficiencyBonus(17)).isEqualTo(6);
    }
}
