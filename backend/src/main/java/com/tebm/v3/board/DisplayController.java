package com.tebm.v3.board;

import com.tebm.v3.board.BoardDtos.DisplayResponse;
import com.tebm.v3.asset.AssetController;
import com.tebm.v3.common.NotFoundException;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Tela dos jogadores: acompanha sozinha a cena que o Mestre estiver mostrando. */
@RestController
public class DisplayController {

    private final BoardService boards;
    private final AssetController assets;

    public DisplayController(BoardService boards, AssetController assets) {
        this.boards = boards;
        this.assets = assets;
    }

    @GetMapping("/api/v1/display")
    public ResponseEntity<DisplayResponse> current() {
        DisplayResponse display = boards.display();
        return display == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(display);
    }

    /** O Nginx da porta dos jogadores troca /api/v1/assets por este endereço: conhecer o id de uma imagem não basta. */
    @GetMapping("/api/v1/display/assets/{id}")
    public ResponseEntity<Resource> image(@PathVariable UUID id) {
        if (!boards.shows(id)) {
            throw new NotFoundException("Imagem não encontrada.");
        }
        return assets.download(id);
    }
}
