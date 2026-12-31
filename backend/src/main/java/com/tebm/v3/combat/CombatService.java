package com.tebm.v3.combat;

import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TurnUse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Iniciativa, turnos e rodadas. A iniciativa é o resultado do dado físico, informado pelo Mestre. */
@Service
public class CombatService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final ChronicleService chronicle;

    public CombatService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle) {
        this.scenes = scenes;
        this.tokens = tokens;
        this.chronicle = chronicle;
    }

    @Transactional
    public void start(UUID sceneId, Map<UUID, Integer> initiatives) {
        Scene scene = scenes.require(sceneId);
        if (scene.inCombat()) {
            throw new RuleViolationException("O combate já começou.");
        }
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        List<Token> order = TurnOrder.of(all, t -> initiatives.get(t.getId())).stream().filter(t -> !t.isOutOfFight()).toList();
        if (order.isEmpty()) {
            throw new RuleViolationException("Informe a iniciativa de pelo menos um participante.");
        }
        Token first = order.getFirst();
        chronicle.recordStart(scene, "O combate começou. Turno de " + first.getName() + "." + regenerationMessage(first), all);
        all.forEach(t -> t.setInitiative(initiatives.get(t.getId())));
        order.forEach(Token::startTurnUse); // reações gastas no combate anterior
        begin(scene, first, 1);
    }

    @Transactional
    public void nextTurn(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        requireCombat(scene);
        TurnOrder.Next next = TurnOrder.after(tokens.findBySceneIdOrderByCreatedAt(sceneId), scene.getActiveTokenId())
                .orElseThrow(() -> new RuleViolationException("Ninguém mais está de pé na iniciativa."));
        int round = scene.getRound() + (next.newRound() ? 1 : 0);
        beginTurn(scene, next.token(), round, "Turno de " + next.token().getName() + ".");
    }

    @Transactional
    public void end(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        requireCombat(scene);
        chronicle.record(scene, "O combate terminou.");
        scene.setTurn(0, null);
    }

    /** O token vai sair da cena: se for a vez dele, a vez passa adiante. */
    public void leave(Scene scene, Token leaving) {
        if (!leaving.getId().equals(scene.getActiveTokenId())) {
            return;
        }
        TurnOrder.after(tokens.findBySceneIdOrderByCreatedAt(scene.getId()), leaving.getId())
                .filter(next -> !next.token().getId().equals(leaving.getId()))
                .ifPresentOrElse(next -> {
                    next.token().beginTurn();
                    scene.setTurn(scene.getRound() + (next.newRound() ? 1 : 0), next.token().getId());
                }, () -> scene.setTurn(0, null));
    }

    private void beginTurn(Scene scene, Token token, int round, String message) {
        chronicle.record(scene, round, message + regenerationMessage(token), List.of(token));
        begin(scene, token, round);
    }

    private static void begin(Scene scene, Token token, int round) {
        token.beginTurn();
        scene.setTurn(round, token.getId());
    }

    private static String regenerationMessage(Token token) {
        int regained = token.regeneration();
        return regained > 0 ? " " + token.getName() + " regenerou " + regained + " PV." : "";
    }

    private static void requireCombat(Scene scene) {
        if (!scene.inCombat()) {
            throw new RuleViolationException("Não há combate em andamento.");
        }
    }
}
