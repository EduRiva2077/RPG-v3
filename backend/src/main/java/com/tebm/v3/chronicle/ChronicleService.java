package com.tebm.v3.chronicle;

import com.tebm.v3.character.CharacterRepository;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.item.Packing;
import com.tebm.v3.puzzle.Puzzle;
import com.tebm.v3.scene.CellSet;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Memória da luta: registra o que aconteceu e desfaz a última ação. */
@Service
public class ChronicleService {

    private final ChronicleRepository entries;
    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final CharacterRepository characters;

    public ChronicleService(ChronicleRepository entries, SceneRepository scenes, TokenRepository tokens,
                            CharacterRepository characters) {
        this.characters = characters;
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
        save(scene, round, message, tokens, null, null, null, null);
    }

    /** Para mudanças de névoa, terreno, paredes e objetos. */
    public void recordCells(Scene scene, String message) {
        save(scene, scene.getRound(), message, List.of(), cells(scene), null, null, null);
    }

    /** Para puzzles, que também podem abrir portas. */
    public void recordPuzzles(Scene scene, String message) {
        save(scene, scene.getRound(), message, List.of(), cells(scene), scene.getPuzzles(), null, null);
    }

    /** Para itens gastos na mesa: desfazer devolve o item. */
    public void recordItem(Scene scene, String message, PlayerCharacter owner, InventoryEntry used, List<Token> tokens) {
        save(scene, scene.getRound(), message, tokens, null, null, new PreviousState.Carried(owner.getId(), null, used), null);
    }

    /** O começo do combate mexe em todos: guarda também a iniciativa que cada um tinha. */
    public void recordStart(Scene scene, String message, List<Token> all) {
        save(scene, 1, message, all, null, null, null, all.stream().filter(t -> t.getInitiative() != null)
                .collect(Collectors.toMap(Token::getId, Token::getInitiative)));
    }

    private static PreviousState.Cells cells(Scene scene) {
        return new PreviousState.Cells(scene.isFogEnabled(), scene.getRevealed().encode(), scene.getDifficult().encode(),
                scene.getWalls().encode(), scene.getProps());
    }

    private void save(Scene scene, int round, String message, List<Token> tokens, PreviousState.Cells cells,
                      List<Puzzle> puzzles, PreviousState.Carried carried, Map<UUID, Integer> initiatives) {
        entries.save(new ChronicleEntry(scene.getId(), round, message, new PreviousState(
                scene.getRound(), scene.getActiveTokenId(), tokens.stream().map(Token::state).toList(), cells, puzzles, carried, initiatives)));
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
        if (previous.initiatives() != null) {
            tokens.findBySceneIdOrderByCreatedAt(sceneId).forEach(t -> t.setInitiative(previous.initiatives().get(t.getId())));
        }
        if (previous.cells() != null) {
            PreviousState.Cells c = previous.cells();
            scene.setCells(c.fogEnabled(), CellSet.decode(c.revealed()), CellSet.decode(c.difficult()));
            if (c.walls() != null) { // linhas anteriores às paredes não as conhecem
                scene.setScenery(CellSet.decode(c.walls()), c.props());
            }
        }
        if (previous.puzzles() != null) {
            scene.setPuzzles(scene.getPuzzles().stream().map(p -> p.rewound(previous.puzzles())).toList());
        }
        if (previous.carried() != null) {
            characters.findById(previous.carried().characterId())
                    .ifPresent(c -> c.carry(previous.carried().used() == null ? previous.carried().inventory()
                            : Packing.back(c.getSheet().inventory(), previous.carried().used()), c.getSheet().coins()));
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
