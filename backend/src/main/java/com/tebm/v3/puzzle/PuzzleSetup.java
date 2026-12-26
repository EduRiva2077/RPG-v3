package com.tebm.v3.puzzle;

import com.tebm.v3.puzzle.Puzzle.Kind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * O que o Mestre define. text, options e as dicas reveladas são dos jogadores; answers, order, failure e reward só dele.
 * propId liga uma porta que se abre quando o puzzle é resolvido.
 */
public record PuzzleSetup(
        @NotBlank @Size(max = 120) String title, @NotNull Kind kind, @Size(max = 3000) String text, UUID imageAssetId,
        /* ENIGMA: respostas aceitas; COMBINACAO: só a primeira vale */ @Size(max = 10) List<@NotBlank @Size(max = 120) String> answers,
        /* SEQUENCIA: o que dá para acionar */ @Size(max = 10) List<@NotBlank @Size(max = 40) String> options,
        /* SEQUENCIA: posições de options na ordem certa */ @Size(max = 12) List<@NotNull @Min(0) Integer> order,
        /* LUZES: lado do painel */ @Min(0) @Max(5) int size,
        @Size(max = 6) List<@NotNull @Valid Hint> hints, @Min(1) @Max(20) Integer maxAttempts,
        @Size(max = 1000) String failure, @Size(max = 1000) String reward, UUID propId
) {

    /** dc é a CD do teste que revela a dica; null quando ela vem de graça. */
    public record Hint(@NotBlank @Size(max = 500) String text, @Min(1) @Max(30) Integer dc) {
    }

    public PuzzleSetup {
        answers = answers == null ? List.of() : List.copyOf(answers);
        options = options == null ? List.of() : List.copyOf(options);
        order = order == null ? List.of() : List.copyOf(order);
        hints = hints == null ? List.of() : List.copyOf(hints);
    }

    /** null quando dá para resolver. */
    String problem() {
        return switch (kind) {
            case ENIGMA -> answers.isEmpty() || answers.stream().anyMatch(a -> plain(a).isEmpty()) ? "Escreva pelo menos uma resposta aceita." : null;
            case COMBINACAO -> answers.isEmpty() || !answers.getFirst().trim().matches("[\\p{L}\\d]{2,10}")
                    ? "A combinação tem de 2 a 10 letras ou números, sem espaços." : null;
            case SEQUENCIA -> options.size() < 2 ? "Informe pelo menos duas peças para acionar."
                    : order.size() < 2 ? "Monte a ordem certa com pelo menos dois passos."
                    : order.stream().anyMatch(i -> i >= options.size()) ? "A ordem usa uma peça que não existe." : null;
            case LUZES -> size < 2 ? "O painel tem de 2 a 5 luzes de lado." : null;
        };
    }

    boolean accepts(String text) {
        return kind == Kind.COMBINACAO ? answers.getFirst().trim().equalsIgnoreCase(text.trim())
                : answers.stream().anyMatch(a -> plain(a).equals(plain(text)));
    }

    /** "A Sombra!" e "sombra" são a mesma resposta. */
    static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").strip().replaceFirst("^(?:(?:o|a|os|as|um|uma|e|eh) )+", "");
    }
}
