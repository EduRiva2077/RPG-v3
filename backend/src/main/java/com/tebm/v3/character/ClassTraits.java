package com.tebm.v3.character;

import com.tebm.v3.token.AbilityScores;

import java.util.List;
import java.util.Set;

/** O que as regras perguntam a uma classe, seja do livro ou criada pelo Mestre. */
public interface ClassTraits {

    enum Casting { NONE, FULL, HALF, THIRD, PACT }

    String label();

    int hitDie();

    List<String> saves();

    /** null para quem não conjura. */
    String spellAbility();

    Casting casting();

    /** Rótulo da lista de magias que a classe usa. */
    String spellList();

    Set<Proficiency> proficiencies();

    Set<Proficiency> multiclassProficiencies();

    /** Armas específicas, por id. */
    Set<String> weapons();

    int skillChoices();

    int attacksPerAction(int level);

    boolean increasesAbilityAt(int level);

    /** null quando os valores permitem combinar esta classe com outra. */
    String multiclassRefusal(AbilityScores a);

    /** Quantidade de espaços de magia para cada nível de magia (1 a 9). */
    default int[] slots(int level) {
        return CharacterClass.slots(casting(), level);
    }

    default boolean pact() {
        return casting() == Casting.PACT;
    }

    /** Quantos níveis esta classe soma na tabela de conjurador multiclasse; Magia de Pacto fica à parte. */
    default int casterLevels(int level) {
        return switch (casting()) {
            case FULL -> level;
            case HALF -> level / 2;
            case THIRD -> level / 3;
            default -> 0;
        };
    }
}
