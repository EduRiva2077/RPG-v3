package com.tebm.v3.chronicle;

import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Memória da luta: registra o que aconteceu e desfaz a última ação. */
@Service
public class ChronicleService {

    private final ChronicleRepository entries;
    private final SceneRepository scenes;
    private final TokenRepository tokens;

    public ChronicleService(ChronicleRepository entries, SceneRepository scenes, TokenRepository tokens) {
        this.entries = entries;
        this.scenes = scenes;
        this.tokens = tokens;
    }

    /** Chamar ANTES de alterar a cena ou o token: o estado atual vira o ponto de retorno. */
    public void record(Scene scene, Token token, String message) {
        record(scene, token, scene.getRound(), message);
    }

    /** Variante para mudanças de turno, em que a linha pertence à rodada que está começando. */
    public void record(Scene scene, Token token, int round, String message) {
        entries.save(ChronicleEntry.before(scene, token, round, message));
    }

    public List<ChronicleEntry> latest(UUID sceneId) {
        return entries.findTop60BySceneIdOrderByIdDesc(sceneId);
    }

    @Transactional
    public void undo(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        ChronicleEntry last = entries.findFirstBySceneIdOrderByIdDesc(sceneId)
                .filter(ChronicleEntry::isUndoable)
                .orElseThrow(() -> new RuleViolationException("Não há nada para desfazer."));
        last.restore(scene, last.getTokenId() == null ? null : tokens.require(sceneId, last.getTokenId()));
        entries.delete(last);
    }

    /** Impede desfazer além deste ponto (token removido, mapa redimensionado). */
    public void seal(UUID sceneId) {
        entries.seal(sceneId);
    }

    public void deleteAll(UUID sceneId) {
        entries.deleteBySceneId(sceneId);
    }
}
