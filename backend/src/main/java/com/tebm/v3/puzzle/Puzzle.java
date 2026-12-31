package com.tebm.v3.puzzle;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Um desafio da cena. setup é o que o Mestre escreveu, com a solução; o resto é o andamento. entered guarda o que já foi
 * acionado: os passos certos na SEQUENCIA, as luzes acesas em LUZES.
 */
public record Puzzle(UUID id, PuzzleSetup setup, Status status, boolean shown, int hintsRevealed, int attempts, List<Integer> entered) {

    public enum Kind {
        ENIGMA("Enigma"), COMBINACAO("Fechadura com combinação"), SEQUENCIA("Sequência"), LUZES("Painel de luzes");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum Status { OPEN, SOLVED, FAILED }

    static Puzzle of(UUID id, PuzzleSetup setup, List<Integer> start) {
        return new Puzzle(id, setup, Status.OPEN, false, 0, 0, start);
    }

    /** null = sem limite. */
    Integer attemptsLeft() {
        return setup.maxAttempts() == null ? null : Integer.valueOf(Math.max(0, setup.maxAttempts() - attempts));
    }

    /** Volta só o andamento: um puzzle criado ou refeito depois da ação desfeita fica como está agora. */
    public Puzzle rewound(List<Puzzle> before) {
        return before.stream().filter(p -> p.id.equals(id) && p.setup.equals(setup)).findFirst()
                .map(p -> p.showing(shown)).orElse(this);
    }

    Puzzle showing(boolean shown) {
        return new Puzzle(id, setup, status, shown, hintsRevealed, attempts, entered);
    }

    Puzzle hinting(int hintsRevealed) {
        return new Puzzle(id, setup, status, shown, hintsRevealed, attempts, entered);
    }

    Puzzle solved() {
        return new Puzzle(id, setup, Status.SOLVED, shown, hintsRevealed, attempts, entered);
    }

    private Puzzle entering(List<Integer> entered) {
        return new Puzzle(id, setup, status, shown, hintsRevealed, attempts, entered);
    }

    private Puzzle missed(List<Integer> entered) {
        boolean out = setup.maxAttempts() != null && attempts + 1 >= setup.maxAttempts();
        return new Puzzle(id, setup, out ? Status.FAILED : status, shown, hintsRevealed, attempts + 1, entered);
    }

    /** Resposta falada ou combinação digitada. */
    Puzzle answer(String text) {
        return setup.accepts(text) ? solved() : missed(entered);
    }

    /** Alavanca, runa ou luz acionada. */
    Puzzle press(int index) {
        if (setup.kind() == Kind.LUZES) {
            List<Integer> lit = toggled(setup.size(), entered, index);
            return lit.size() == setup.size() * setup.size() ? entering(lit).solved() : entering(lit);
        }
        if (setup.order().get(entered.size()) != index) {
            return missed(List.of()); // um passo errado e tudo volta ao começo
        }
        List<Integer> next = new ArrayList<>(entered);
        next.add(index);
        return next.size() == setup.order().size() ? entering(next).solved() : entering(next);
    }

    /** Acionar uma luz inverte ela e as vizinhas de cima, de baixo e dos lados. */
    static List<Integer> toggled(int size, List<Integer> lit, int index) {
        return IntStream.range(0, size * size).filter(i -> {
            int distance = Math.abs(i / size - index / size) + Math.abs(i % size - index % size);
            return (distance <= 1) != lit.contains(i);
        }).boxed().toList();
    }
}
