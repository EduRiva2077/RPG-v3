package com.tebm.v3.token;

import com.tebm.v3.asset.AssetService;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.combat.CombatService;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.movement.MovementRules;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.TokenDtos.CreateTokenRequest;
import com.tebm.v3.token.TokenDtos.TokenRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TokenService {

    private final TokenRepository tokens;
    private final SceneRepository scenes;
    private final ChronicleService chronicle;
    private final CombatService combat;
    private final AssetService assets;

    public TokenService(TokenRepository tokens, SceneRepository scenes, ChronicleService chronicle,
                        CombatService combat, AssetService assets) {
        this.tokens = tokens;
        this.scenes = scenes;
        this.chronicle = chronicle;
        this.combat = combat;
        this.assets = assets;
    }

    @Transactional
    public UUID create(UUID sceneId, CreateTokenRequest request) {
        Scene scene = scenes.require(sceneId);
        assets.requireExists(request.sheet().imageAssetId());
        List<Token> others = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        Token token = Token.create(sceneId, request.sheet());
        MovementRules.Point spot = MovementRules.nearestFreeSpot(scene, token, others, request.x(), request.y())
                .orElseThrow(() -> new RuleViolationException("Não há espaço livre no mapa para este token."));
        token.moveTo(spot.x(), spot.y());
        return tokens.save(token).getId();
    }

    @Transactional
    public void edit(UUID sceneId, UUID tokenId, TokenRequest request) {
        assets.requireExists(request.imageAssetId());
        tokens.require(sceneId, tokenId).edit(request);
    }

    @Transactional
    public void delete(UUID sceneId, UUID tokenId) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        combat.leave(scene, token);
        tokens.delete(token);
        chronicle.seal(sceneId);
    }

    @Transactional
    public void changeHitPoints(UUID sceneId, UUID tokenId, int delta) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        int before = token.getHitPoints();
        int after = Math.max(0, Math.min(token.getMaxHitPoints(), before + delta));
        if (after == before) {
            return;
        }
        String message = after < before
                ? token.getName() + " sofreu " + -delta + " de dano" + (after == 0 ? " e caiu." : ".")
                : token.getName() + " recuperou " + (after - before) + " PV.";
        chronicle.record(scene, token, message);
        token.setHitPoints(after);
    }

    @Transactional
    public void changeConditions(UUID sceneId, UUID tokenId, Set<Condition> conditions) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        if (token.getConditions().equals(conditions)) {
            return;
        }
        String added = labels(conditions, token.getConditions());
        String removed = labels(token.getConditions(), conditions);
        String message = token.getName()
                + (added.isEmpty() ? "" : " recebeu " + added)
                + (added.isEmpty() || removed.isEmpty() ? "" : " e")
                + (removed.isEmpty() ? "" : " não está mais " + removed) + ".";
        chronicle.record(scene, token, message);
        token.setConditions(conditions);
    }

    private static String labels(Set<Condition> from, Set<Condition> except) {
        return from.stream().filter(c -> !except.contains(c)).sorted()
                .map(Condition::label).collect(Collectors.joining(", "));
    }
}
