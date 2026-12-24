package com.tebm.v3.board;

import com.tebm.v3.board.BoardDtos.DisplayResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tela dos jogadores: acompanha sozinha a cena que o Mestre estiver mostrando. */
@RestController
public class DisplayController {

    private final BoardService boards;

    public DisplayController(BoardService boards) {
        this.boards = boards;
    }

    @GetMapping("/api/v1/display")
    public ResponseEntity<DisplayResponse> current() {
        DisplayResponse display = boards.display();
        return display == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(display);
    }
}
