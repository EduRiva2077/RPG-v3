package com.tebm.v3.movement;

import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.movement.MovementRules.Move;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class MovementService {

    public enum Mode { MASTER, PLAY }

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final ChronicleService chronicle;

    public MovementService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.chronicle = chronicle;
    }

    @Transactional(readOnly = true)
    public Move preview(UUID sceneId, UUID tokenId, double x, double y, Mode mode) {
        return resolve(scenes.require(sceneId), tokens.require(sceneId, tokenId), x, y, mode);
    }

    @Transactional
    public void move(UUID sceneId, UUID tokenId, double x, double y, Mode mode) {
        Scene scene = scenes.require(sceneId);
        Token token = tokens.require(sceneId, tokenId);
        Move move = resolve(scene, token, x, y, mode);
        if (!move.allowed()) {
            throw new RuleViolationException(move.reason() + ".");
        }
        if (move.x() == token.getX() && move.y() == token.getY()) {
            return;
        }
        chronicle.record(scene, mode == Mode.MASTER
                ? token.getName() + " foi reposicionado."
                : token.getName() + " moveu " + meters(move.distanceM()) + " m."
                        + (move.warnings().isEmpty() ? "" : " " + String.join(". ", move.warnings()) + "."), token);
        token.moveTo(move.x(), move.y());
        if (move.limited()) {
            token.setMovementUsedM(move.usedM());
        }
    }

    private Move resolve(Scene scene, Token token, double x, double y, Mode mode) {
        return mode == Mode.MASTER
                ? MovementRules.place(scene, token, x, y)
                : MovementRules.play(scene, token, tokens.findBySceneIdOrderByCreatedAt(scene.getId()), x, y);
    }

    private static String meters(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros()
                .toPlainString().replace('.', ',');
    }
}
