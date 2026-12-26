package com.tebm.v3.puzzle;

import com.tebm.v3.puzzle.Puzzle.Kind;
import com.tebm.v3.puzzle.Puzzle.Status;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class PuzzleDtos {

    private PuzzleDtos() {
    }

    /** text para ENIGMA e COMBINACAO; press para SEQUENCIA e LUZES. */
    public record AttemptRequest(@Size(max = 200) String text, @Min(0) @Max(24) Integer press) {
    }

    public record ShowRequest(boolean shown) {
    }

    public record KindResponse(Kind id, String label) {
    }

    /** O que vai para a tela dos jogadores: nunca a solução, a consequência ou as dicas ainda fechadas. */
    public record DisplayPuzzle(UUID id, String title, Kind kind, String text, UUID imageAssetId, List<String> options, int size,
                                /* casas da combinação ou passos da sequência */ int length, List<Integer> entered, List<String> hints,
                                Integer attemptsLeft, Status status) {
        public static DisplayPuzzle of(Puzzle p) {
            PuzzleSetup s = p.setup();
            return new DisplayPuzzle(p.id(), s.title(), s.kind(), s.text(), s.imageAssetId(), s.options(), s.size(),
                    s.kind() == Kind.COMBINACAO ? s.answers().getFirst().trim().length() : s.order().size(), p.entered(),
                    s.hints().stream().limit(p.hintsRevealed()).map(PuzzleSetup.Hint::text).toList(), p.attemptsLeft(), p.status());
        }
    }
}
