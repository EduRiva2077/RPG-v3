package com.tebm.v3.divine;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.token.AbilityScores;

import java.util.Set;

/**
 * Talento divino lido do livro.
 *
 * @param requirement texto do pré-requisito; null quando não há
 * @param abilities   basta uma delas chegar a score
 * @param requiredClass classe que precisa estar no 20º nível
 */
public record DivineTalent(String id, String name, String requirement, int minRank, Set<String> abilities, int score,
                           CharacterClass requiredClass, String text, int page) {

    /** null quando pode ser escolhido. classLevel é o nível em requiredClass; null para criaturas, que o Mestre julga. */
    public String refusal(int rank, AbilityScores scores, Integer classLevel) {
        if (rank < minRank) {
            return name + " exige Posto Divino " + minRank;
        }
        if (score > 0 && abilities.stream().noneMatch(a -> scores.score(a) >= score)) {
            return name + " exige " + String.join(" ou ", abilities.stream().sorted().toList()) + " " + score;
        }
        return requiredClass != null && classLevel != null && classLevel < 20
                ? name + " exige 20 níveis de " + requiredClass.label().toLowerCase() : null;
    }
}
