package com.tebm.v3.oracle;

import com.tebm.v3.oracle.OracleService.Answer;
import com.tebm.v3.oracle.OracleService.RulingResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/campaigns/{campaignId}")
public class OracleController {

    public record QuestionRequest(@NotBlank @Size(max = 500) String question) {
    }

    public record RulingRequest(@NotBlank @Size(max = 160) String title, @NotBlank @Size(max = 4000) String ruling) {
    }

    private final OracleService service;

    public OracleController(OracleService service) {
        this.service = service;
    }

    @PostMapping("/oracle")
    public Answer ask(@PathVariable UUID campaignId, @Valid @RequestBody QuestionRequest request) {
        return service.ask(campaignId, request.question());
    }

    @GetMapping("/rulings")
    public List<RulingResponse> rulings(@PathVariable UUID campaignId) {
        return service.rulings(campaignId);
    }

    @PostMapping("/rulings")
    @ResponseStatus(HttpStatus.CREATED)
    public RulingResponse register(@PathVariable UUID campaignId, @Valid @RequestBody RulingRequest request) {
        return service.register(campaignId, request.title(), request.ruling());
    }

    @DeleteMapping("/rulings/{rulingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forget(@PathVariable UUID campaignId, @PathVariable UUID rulingId) {
        service.forget(campaignId, rulingId);
    }
}
