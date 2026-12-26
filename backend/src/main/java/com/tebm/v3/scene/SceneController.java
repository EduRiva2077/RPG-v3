package com.tebm.v3.scene;

import java.util.Arrays;
import com.tebm.v3.scene.SceneDtos.PropTypeResponse;
import com.tebm.v3.scene.SceneDtos.PropRequest;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import com.tebm.v3.scene.SceneDtos.FogRequest;
import com.tebm.v3.scene.SceneDtos.PaintRequest;
import com.tebm.v3.scene.SceneDtos.SceneRequest;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SceneController {

    private final SceneService service;
    private final BoardService boards;

    public SceneController(SceneService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    @GetMapping("/campaigns/{campaignId}/scenes")
    public List<SceneResponse> list(@PathVariable UUID campaignId) {
        return service.list(campaignId);
    }

    @PostMapping("/campaigns/{campaignId}/scenes")
    @ResponseStatus(HttpStatus.CREATED)
    public SceneResponse create(@PathVariable UUID campaignId, @Valid @RequestBody SceneRequest request) {
        return service.create(campaignId, request);
    }

    @PutMapping("/scenes/{sceneId}")
    public BoardResponse update(@PathVariable UUID sceneId, @Valid @RequestBody SceneRequest request) {
        service.update(sceneId, request);
        return boards.get(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/cells")
    public BoardResponse paint(@PathVariable UUID sceneId, @Valid @RequestBody PaintRequest request) {
        service.paint(sceneId, request);
        return boards.get(sceneId);
    }

    @GetMapping("/scene-props")
    public List<PropTypeResponse> propTypes() {
        return Arrays.stream(Prop.Type.values()).map(t -> new PropTypeResponse(t, t.label(), t.solid())).toList();
    }

    @PostMapping("/scenes/{sceneId}/props")
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse addProp(@PathVariable UUID sceneId, @Valid @RequestBody PropRequest request) {
        service.addProp(sceneId, request);
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/props/{propId}")
    public BoardResponse changeProp(@PathVariable UUID sceneId, @PathVariable UUID propId, @Valid @RequestBody PropRequest request) {
        service.changeProp(sceneId, propId, request);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}/props/{propId}")
    public BoardResponse removeProp(@PathVariable UUID sceneId, @PathVariable UUID propId) {
        service.removeProp(sceneId, propId);
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/fog")
    public BoardResponse fog(@PathVariable UUID sceneId, @RequestBody FogRequest request) {
        service.setFog(sceneId, request.enabled());
        return boards.get(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/present")
    public BoardResponse present(@PathVariable UUID sceneId) {
        service.present(sceneId);
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/player-view")
    public BoardResponse playerView(@PathVariable UUID sceneId, @Valid @RequestBody PlayerView view) {
        service.setPlayerView(sceneId, view);
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/handout")
    public BoardResponse handout(@PathVariable UUID sceneId, @Valid @RequestBody Handout handout) {
        service.setHandout(sceneId, handout);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}/handout")
    public BoardResponse hideHandout(@PathVariable UUID sceneId) {
        service.setHandout(sceneId, null);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID sceneId) {
        service.delete(sceneId);
    }
}
