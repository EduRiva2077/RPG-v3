package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.PowerRequest;
import com.tebm.v3.action.ActionDtos.PowerPreview;
import com.tebm.v3.action.ActionDtos.AttackRequest;
import com.tebm.v3.action.ActionDtos.AttackResponse;
import com.tebm.v3.action.ActionDtos.D20Request;
import com.tebm.v3.action.ActionDtos.OptionsResponse;
import com.tebm.v3.action.ActionDtos.SlotsRequest;
import com.tebm.v3.action.ActionDtos.SpellPreview;
import com.tebm.v3.action.ActionDtos.SpellRequest;
import com.tebm.v3.action.ActionDtos.TurnActionRequest;
import com.tebm.v3.action.ActionDtos.UseItemRequest;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/scenes/{sceneId}")
public class ActionController {

    private final ActionService service;
    private final PowerService powers;
    private final ItemUseService items;
    private final BoardService boards;

    public ActionController(ActionService service, PowerService powers, ItemUseService items, BoardService boards) {
        this.items = items;
        this.powers = powers;
        this.service = service;
        this.boards = boards;
    }

    @GetMapping("/tokens/{tokenId}/actions")
    public OptionsResponse options(@PathVariable UUID sceneId, @PathVariable UUID tokenId) {
        return service.options(sceneId, tokenId);
    }

    @PostMapping("/attack")
    public AttackResponse attack(@PathVariable UUID sceneId, @Valid @RequestBody AttackRequest request) {
        AttackResponse r = service.attack(sceneId, request);
        boolean done = r.roll() != null && (!r.roll().hit() || r.damage() != null);
        return new AttackResponse(r.preview(), r.roll(), r.damage(), r.effect(), done ? boards.get(sceneId) : null);
    }

    @PostMapping("/spell/preview")
    public SpellPreview previewSpell(@PathVariable UUID sceneId, @Valid @RequestBody SpellRequest request) {
        return service.previewSpell(sceneId, request);
    }

    @PostMapping("/spell")
    public BoardResponse cast(@PathVariable UUID sceneId, @Valid @RequestBody SpellRequest request) {
        service.cast(sceneId, request);
        return boards.get(sceneId);
    }

    @PostMapping("/tokens/{tokenId}/powers/preview")
    public PowerPreview previewPower(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @Valid @RequestBody PowerRequest request) {
        return powers.preview(sceneId, tokenId, request);
    }

    @PostMapping("/tokens/{tokenId}/powers")
    public BoardResponse usePower(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @Valid @RequestBody PowerRequest request) {
        powers.use(sceneId, tokenId, request);
        return boards.get(sceneId);
    }

    @PostMapping("/tokens/{tokenId}/items")
    public BoardResponse useItem(@PathVariable UUID sceneId, @PathVariable UUID tokenId, @Valid @RequestBody UseItemRequest request) {
        items.use(sceneId, tokenId, request);
        return boards.get(sceneId);
    }

    @PostMapping("/tokens/{tokenId}/turn-action")
    public BoardResponse turnAction(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                    @Valid @RequestBody TurnActionRequest request) {
        service.turnAction(sceneId, tokenId, request.action());
        return boards.get(sceneId);
    }

    @PostMapping("/tokens/{tokenId}/death-save")
    public BoardResponse deathSave(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                   @Valid @RequestBody D20Request request) {
        service.deathSave(sceneId, tokenId, request.d20());
        return boards.get(sceneId);
    }

    @PostMapping("/tokens/{tokenId}/concentration")
    public BoardResponse concentration(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                                       @Valid @RequestBody D20Request request) {
        service.concentrationSave(sceneId, tokenId, request.d20());
        return boards.get(sceneId);
    }

    @DeleteMapping("/tokens/{tokenId}/concentration")
    public BoardResponse endConcentration(@PathVariable UUID sceneId, @PathVariable UUID tokenId) {
        service.endConcentration(sceneId, tokenId);
        return boards.get(sceneId);
    }

    @PutMapping("/tokens/{tokenId}/slots")
    public BoardResponse slots(@PathVariable UUID sceneId, @PathVariable UUID tokenId,
                               @Valid @RequestBody SlotsRequest request) {
        service.setSlots(sceneId, tokenId, request.level(), request.used());
        return boards.get(sceneId);
    }
}
