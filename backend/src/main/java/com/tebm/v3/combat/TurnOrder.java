package com.tebm.v3.combat;

import com.tebm.v3.token.Token;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** Ordem de iniciativa: maior resultado primeiro; empate pela Destreza e depois por ordem de criação. */
public final class TurnOrder {

    public record Next(Token token, boolean newRound) {
    }

    private TurnOrder() {
    }

    public static List<Token> of(List<Token> tokens) {
        return of(tokens, Token::getInitiative);
    }

    /** A ordem que estas iniciativas dariam, sem mudar os tokens. */
    static List<Token> of(List<Token> tokens, Function<Token, Integer> initiative) {
        return tokens.stream()
                .filter(t -> initiative.apply(t) != null)
                .sorted(Comparator.comparing(initiative).reversed()
                        .thenComparing(t -> -t.getAbilities().dexterity())
                        .thenComparing(Token::getCreatedAt))
                .toList();
    }

    static Optional<Next> after(List<Token> tokens, UUID activeId) {
        List<Token> order = of(tokens);
        int current = -1;
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).getId().equals(activeId)) {
                current = i;
            }
        }
        for (int step = 1; step <= order.size(); step++) {
            int index = current + step;
            Token candidate = order.get(index % order.size());
            if (!candidate.isOutOfFight()) {
                return Optional.of(new Next(candidate, index >= order.size()));
            }
        }
        return Optional.empty();
    }
}
