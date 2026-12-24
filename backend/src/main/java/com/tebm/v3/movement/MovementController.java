package com.tebm.v3.movement;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import com.tebm.v3.movement.MovementRules.Move;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenes/{sceneId}/tokens/{tokenId}/position")
public class MovementController {

    public record MoveRequest(double x, double y, @NotNull MovementService.Mode mode) {
    }

    private final MovementService service;
    private final BoardService boards;

    public MovementController(MovementService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    /** Consulta feita durante o arrasto; não altera nada. */
    @PostMapping("/preview")
    public Move preview(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @Valid @RequestBody MoveRequest r) {
        return service.preview(sceneId, tokenId, r.x(), r.y(), r.mode());
    }

    @PatchMapping
    public BoardResponse move(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                              @Valid @RequestBody MoveRequest r) {
        service.move(sceneId, tokenId, r.x(), r.y(), r.mode());
        return boards.get(sceneId);
    }
}
