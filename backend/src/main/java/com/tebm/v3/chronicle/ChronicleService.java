package com.tebm.v3.chronicle;

import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.scene.CellSet;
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

    /** Chamar ANTES de alterar a cena ou os tokens: o estado atual vira o ponto de retorno. */
    public void record(Scene scene, String message, Token... tokens) {
        record(scene, scene.getRound(), message, List.of(tokens));
    }

    /** round é a rodada em que a linha aparece: em mudanças de turno, a que está começando. */
    public void record(Scene scene, int round, String message, List<Token> tokens) {
        save(scene, round, message, tokens, null);
    }

    /** Para mudanças de névoa, terreno, paredes e objetos. */
    public void recordCells(Scene scene, String message) {
        save(scene, scene.getRound(), message, List.of(), new PreviousState.Cells(
                scene.isFogEnabled(), scene.getRevealed().encode(), scene.getDifficult().encode(),
                scene.getWalls().encode(), scene.getProps()));
    }

    private void save(Scene scene, int round, String message, List<Token> tokens, PreviousState.Cells cells) {
        entries.save(new ChronicleEntry(scene.getId(), round, message, new PreviousState(
                scene.getRound(), scene.getActiveTokenId(), tokens.stream().map(Token::state).toList(), cells)));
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
        PreviousState previous = last.getPrevious();
        scene.setTurn(previous.round(), previous.activeTokenId());
        previous.tokens().forEach(state -> tokens.require(sceneId, state.id()).restore(state));
        if (previous.cells() != null) {
            PreviousState.Cells c = previous.cells();
            scene.setCells(c.fogEnabled(), CellSet.decode(c.revealed()), CellSet.decode(c.difficult()));
            if (c.walls() != null) { // linhas anteriores às paredes não as conhecem
                scene.setScenery(CellSet.decode(c.walls()), c.props());
            }
        }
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
