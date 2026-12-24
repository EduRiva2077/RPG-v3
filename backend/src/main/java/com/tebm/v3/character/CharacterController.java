package com.tebm.v3.character;

import org.springframework.web.bind.annotation.RequestParam;
import com.tebm.v3.character.CharacterDtos.SheetFeature;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardService;
import com.tebm.v3.character.CharacterDtos.AwardRequest;
import com.tebm.v3.character.CharacterDtos.CharacterRequest;
import com.tebm.v3.character.CharacterDtos.CharacterResponse;
import com.tebm.v3.character.CharacterDtos.ExperienceRequest;
import com.tebm.v3.character.CharacterDtos.LevelUpPreview;
import com.tebm.v3.character.CharacterDtos.LevelUpRequest;
import com.tebm.v3.character.CharacterDtos.Option;
import com.tebm.v3.character.CharacterDtos.PlaceRequest;
import com.tebm.v3.character.CharacterDtos.RaceOption;
import com.tebm.v3.character.CharacterDtos.SheetCheck;
import com.tebm.v3.character.CharacterDtos.SheetOptions;
import com.tebm.v3.character.CharacterDtos.Spoils;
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

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

@RestController
@RequestMapping("/api/v1")
public class CharacterController {

    private final CharacterService service;
    private final ExperienceService experience;
    private final BoardService boards;

    CharacterController(CharacterService service, ExperienceService experience, BoardService boards) {
        this.service = service;
        this.experience = experience;
        this.boards = boards;
    }

    @GetMapping("/compendium/sheet-options")
    public SheetOptions options() {
        return new SheetOptions(
                Arrays.stream(Race.values()).map(r -> new RaceOption(r, r.label(), r.size().name(), r.speedM())).toList(),
                options(Armor.values(), Armor::label), options(Skill.values(), Skill::label),
                options(Proficiency.values(), Proficiency::label), options(FightingStyle.values(), FightingStyle::label));
    }

    private static <E extends Enum<E>> List<Option> options(E[] values, Function<E, String> label) {
        return Arrays.stream(values).map(v -> new Option(v.name(), label.apply(v))).toList();
    }

    @GetMapping("/campaigns/{campaignId}/characters")
    public List<CharacterResponse> list(@PathVariable UUID campaignId) {
        return service.list(campaignId);
    }

    @PostMapping("/campaigns/{campaignId}/characters")
    @ResponseStatus(HttpStatus.CREATED)
    public CharacterResponse create(@PathVariable UUID campaignId, @Valid @RequestBody CharacterRequest request) {
        return service.create(campaignId, request);
    }

    /** Prévia da ficha em edição; nada é salvo. */
    @PostMapping("/campaigns/{campaignId}/characters/check")
    public SheetCheck check(@PathVariable UUID campaignId, @Valid @RequestBody CharacterRequest request) {
        return service.check(campaignId, request);
    }

    @GetMapping("/characters/{id}")
    public CharacterResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/characters/{id}")
    public CharacterResponse edit(@PathVariable UUID id, @Valid @RequestBody CharacterRequest request) {
        return service.edit(id, request);
    }

    @DeleteMapping("/characters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @GetMapping("/characters/{id}/features")
    public List<SheetFeature> features(@PathVariable UUID id) {
        return service.features(id);
    }

    @PostMapping("/characters/{id}/experience")
    public CharacterResponse gain(@PathVariable UUID id, @Valid @RequestBody ExperienceRequest request) {
        return service.gain(id, request.amount());
    }

    @GetMapping("/characters/{id}/level-up")
    public LevelUpPreview levelUpPreview(@PathVariable UUID id, @RequestParam(required = false) CharacterClass characterClass) {
        return service.levelUpPreview(id, characterClass);
    }

    @PostMapping("/characters/{id}/level-up")
    public CharacterResponse levelUp(@PathVariable UUID id, @Valid @RequestBody LevelUpRequest request) {
        return service.levelUp(id, request);
    }

    @PostMapping("/scenes/{sceneId}/characters")
    @ResponseStatus(HttpStatus.CREATED)
    public BoardResponse place(@PathVariable UUID sceneId, @Valid @RequestBody PlaceRequest request) {
        service.place(sceneId, request);
        return boards.get(sceneId);
    }

    @GetMapping("/scenes/{sceneId}/experience")
    public Spoils spoils(@PathVariable UUID sceneId) {
        return experience.spoils(sceneId);
    }

    @PostMapping("/scenes/{sceneId}/experience")
    public BoardResponse award(@PathVariable UUID sceneId, @Valid @RequestBody AwardRequest request) {
        experience.award(sceneId, request);
        return boards.get(sceneId);
    }

    @DeleteMapping("/scenes/{sceneId}/experience")
    public BoardResponse undoAward(@PathVariable UUID sceneId) {
        experience.undo(sceneId);
        return boards.get(sceneId);
    }
}
