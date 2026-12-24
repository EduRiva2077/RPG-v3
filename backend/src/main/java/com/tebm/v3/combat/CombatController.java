package com.tebm.v3.combat;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenes/{sceneId}/combat")
public class CombatController {

    /** Token -> total de iniciativa. Quem não aparece fica fora da ordem. */
    public record StartCombatRequest(@NotNull Map<UUID, @NotNull @Min(-20) @Max(60) Integer> initiatives) {
    }

    private final CombatService service;
    private final BoardService boards;

    public CombatController(CombatService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    @PostMapping("/start")
    public BoardResponse start(@PathVariable UUID sceneId, @Valid @RequestBody StartCombatRequest request) {
        service.start(sceneId, request.initiatives());
        return boards.get(sceneId);
    }

    @PostMapping("/next-turn")
    public BoardResponse nextTurn(@PathVariable UUID sceneId) {
        service.nextTurn(sceneId);
        return boards.get(sceneId);
    }

    @PostMapping("/end")
    public BoardResponse end(@PathVariable UUID sceneId) {
        service.end(sceneId);
        return boards.get(sceneId);
    }
}
