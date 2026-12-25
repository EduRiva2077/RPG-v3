package com.tebm.v3.board;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardDtos.DisplayResponse;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.cue.Cues;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenes/{sceneId}")
public class BoardController {

    private final BoardService boards;
    private final ChronicleService chronicle;
    private final Cues cues;

    public BoardController(BoardService boards, ChronicleService chronicle, Cues cues) {
        this.cues = cues;
        this.boards = boards;
        this.chronicle = chronicle;
    }

    @GetMapping
    public BoardResponse get(@PathVariable UUID sceneId) {
        return boards.get(sceneId);
    }

    @GetMapping("/display")
    public DisplayResponse display(@PathVariable UUID sceneId) {
        return boards.display(sceneId);
    }

    @PostMapping("/undo")
    public BoardResponse undo(@PathVariable UUID sceneId) {
        chronicle.undo(sceneId);
        cues.clear(sceneId);
        return boards.get(sceneId);
    }
}
