package com.tebm.v3.token;

import com.tebm.v3.token.TokenDtos.ResourceRequest;
import com.tebm.v3.token.TokenDtos.ExhaustionRequest;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import com.tebm.v3.token.TokenDtos.TravelerResponse;
import com.tebm.v3.token.TokenDtos.ConditionResponse;
import com.tebm.v3.token.TokenDtos.ConditionsRequest;
import com.tebm.v3.token.TokenDtos.CreateTokenRequest;
import com.tebm.v3.token.TokenDtos.CreatureRequest;
import com.tebm.v3.token.TokenDtos.HitPointsRequest;
import com.tebm.v3.token.TokenDtos.ImportTokenRequest;
import com.tebm.v3.token.TokenDtos.TemporaryHitPointsRequest;
import com.tebm.v3.token.TokenDtos.TokenRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class TokenController {

    private final TokenService service;
    private final BoardService boards;

    public TokenController(TokenService service, BoardService boards) {
        this.service = service;
        this.boards = boards;
    }

    @GetMapping("/conditions")
    public List<ConditionResponse> conditions() {
        return Arrays.stream(Condition.values()).map(ConditionResponse::from).toList();
    }

    @PostMapping("/scenes/{sceneId}/tokens")
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse create(@PathVariable UUID sceneId, @Valid @RequestBody CreateTokenRequest request) {
        service.create(sceneId, request);
        return boards.get(sceneId);
    }

    @GetMapping("/campaigns/{campaignId}/travelers")
    public List<TravelerResponse> travelers(@PathVariable UUID campaignId, @RequestParam UUID exceptScene) {
        return service.travelers(campaignId, exceptScene);
    }

    @PostMapping("/scenes/{sceneId}/tokens/import")
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse bring(@PathVariable UUID sceneId, @Valid @RequestBody ImportTokenRequest request) {
        service.bring(sceneId, request.tokenId(), request.x(), request.y());
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/tokens/{tokenId}")
    public BoardResponse edit(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                              @Valid @RequestBody TokenRequest request) {
        service.edit(sceneId, tokenId, request);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}/tokens/{tokenId}")
    public BoardResponse delete(@PathVariable UUID sceneId, @PathVariable UUID tokenId) {
        service.delete(sceneId, tokenId);
        return boards.get(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/tokens/{tokenId}/hit-points")
    public BoardResponse hitPoints(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                   @Valid @RequestBody HitPointsRequest request) {
        service.changeHitPoints(sceneId, tokenId, request.delta(), request.damageType(), request.magical());
        return boards.get(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/tokens/{tokenId}/temporary-hit-points")
    public BoardResponse temporaryHitPoints(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                            @Valid @RequestBody TemporaryHitPointsRequest request) {
        service.gainTemporaryHitPoints(sceneId, tokenId, request.amount());
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/tokens/{tokenId}/exhaustion")
    public BoardResponse exhaustion(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                    @Valid @RequestBody ExhaustionRequest request) {
        service.setExhaustion(sceneId, tokenId, request.level());
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/tokens/{tokenId}/creature")
    public BoardResponse creature(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @Valid @RequestBody CreatureRequest request) {
        service.adopt(sceneId, tokenId, request.creature());
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/tokens/{tokenId}/resources")
    public BoardResponse resources(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                   @Valid @RequestBody ResourceRequest request) {
        service.setResource(sceneId, tokenId, request.pool(), request.used());
        return boards.get(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/tokens/{tokenId}/effects")
    public BoardResponse addEffect(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                   @Valid @RequestBody ActiveEffect effect) {
        service.addEffect(sceneId, tokenId, effect);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}/tokens/{tokenId}/effects/{effectId}")
    public BoardResponse removeEffect(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @PathVariable String effectId) {
        service.removeEffect(sceneId, tokenId, effectId);
        return boards.get(sceneId);
    }

    @PutMapping("/scenes/{sceneId}/tokens/{tokenId}/conditions")
    public BoardResponse conditions(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                    @Valid @RequestBody ConditionsRequest request) {
        service.changeConditions(sceneId, tokenId, request.conditions());
        return boards.get(sceneId);
    }
}
