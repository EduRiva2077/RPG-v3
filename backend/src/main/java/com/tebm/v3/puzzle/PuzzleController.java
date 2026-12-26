package com.tebm.v3.puzzle;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import com.tebm.v3.puzzle.PuzzleDtos.AttemptRequest;
import com.tebm.v3.puzzle.PuzzleDtos.ShowRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenes/{sceneId}/puzzles")
public class PuzzleController {

    private final PuzzleService service;
    private final BoardService boards;

    PuzzleController(PuzzleService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse create(@PathVariable UUID sceneId, @Valid @RequestBody PuzzleSetup setup) {
        service.create(sceneId, setup);
        return boards.get(sceneId);
    }

    @PutMapping("/{id}")
    public BoardResponse edit(@PathVariable UUID sceneId, @PathVariable UUID id, @Valid @RequestBody PuzzleSetup setup) {
        service.edit(sceneId, id, setup);
        return boards.get(sceneId);
    }

    @DeleteMapping("/{id}")
    public BoardResponse delete(@PathVariable UUID sceneId, @PathVariable UUID id) {
        service.delete(sceneId, id);
        return boards.get(sceneId);
    }

    @PostMapping("/{id}/attempt")
    public BoardResponse attempt(@PathVariable UUID sceneId, @PathVariable UUID id, @Valid @RequestBody AttemptRequest request) {
        service.attempt(sceneId, id, request);
        return boards.get(sceneId);
    }

    @PostMapping("/{id}/solve")
    public BoardResponse accept(@PathVariable UUID sceneId, @PathVariable UUID id) {
        service.accept(sceneId, id);
        return boards.get(sceneId);
    }

    @PostMapping("/{id}/hint")
    public BoardResponse hint(@PathVariable UUID sceneId, @PathVariable UUID id) {
        service.hint(sceneId, id);
        return boards.get(sceneId);
    }

    @PostMapping("/{id}/reset")
    public BoardResponse reset(@PathVariable UUID sceneId, @PathVariable UUID id) {
        service.reset(sceneId, id);
        return boards.get(sceneId);
    }

    @PutMapping("/{id}/shown")
    public BoardResponse show(@PathVariable UUID sceneId, @PathVariable UUID id, @RequestBody ShowRequest request) {
        service.show(sceneId, id, request.shown());
        return boards.get(sceneId);
    }
}
