package com.tebm.v3.puzzle;

import com.tebm.v3.asset.AssetService;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.puzzle.Puzzle.Kind;
import com.tebm.v3.puzzle.Puzzle.Status;
import com.tebm.v3.puzzle.PuzzleDtos.AttemptRequest;
import com.tebm.v3.scene.Prop;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/** Puzzles de uma cena: montar, tentar, dar dicas e mostrar aos jogadores. */
@Service
@Transactional
public class PuzzleService {

    private static final int MAX = 30;

    private final SceneRepository scenes;
    private final ChronicleService chronicle;
    private final AssetService assets;
    private final Random random = new Random();

    PuzzleService(SceneRepository scenes, ChronicleService chronicle, AssetService assets) {
        this.scenes = scenes;
        this.chronicle = chronicle;
        this.assets = assets;
    }

    public void create(UUID sceneId, PuzzleSetup setup) {
        Scene scene = scenes.require(sceneId);
        if (scene.getPuzzles().size() >= MAX) {
            throw new RuleViolationException("A cena já tem " + MAX + " puzzles.");
        }
        List<Puzzle> next = new ArrayList<>(scene.getPuzzles());
        next.add(fresh(UUID.randomUUID(), scene, setup));
        scene.setPuzzles(next);
    }

    /** Mudar o desafio recomeça o andamento, mas não o que está à mostra. */
    public void edit(UUID sceneId, UUID id, PuzzleSetup setup) {
        Scene scene = scenes.require(sceneId);
        change(scene, id, p -> fresh(id, scene, setup).showing(p.shown()));
    }

    public void delete(UUID sceneId, UUID id) {
        Scene scene = scenes.require(sceneId);
        require(scene, id);
        scene.setPuzzles(scene.getPuzzles().stream().filter(p -> !p.id().equals(id)).toList());
    }

    public void attempt(UUID sceneId, UUID id, AttemptRequest r) {
        Scene scene = scenes.require(sceneId);
        Puzzle before = require(scene, id);
        requireOpen(before);
        PuzzleSetup setup = before.setup();
        boolean pressing = setup.kind() == Kind.SEQUENCIA || setup.kind() == Kind.LUZES;
        int pieces = setup.kind() == Kind.LUZES ? setup.size() * setup.size() : setup.options().size();
        if (pressing ? r.press() == null || r.press() >= pieces : r.text() == null || r.text().isBlank()) {
            throw new RuleViolationException(pressing ? "Escolha uma peça do painel." : "Escreva a tentativa.");
        }
        Puzzle after = pressing ? before.press(r.press()) : before.answer(r.text());
        if (after.status() == Status.SOLVED) {
            solve(scene, after, setup.title() + " foi resolvido.");
            return;
        }
        if (after.attempts() > before.attempts()) {
            chronicle.recordPuzzles(scene, setup.title() + (after.status() == Status.FAILED ? ": as tentativas acabaram."
                    : pressing ? ": passo errado, tudo voltou ao começo." : ": resposta errada."));
        }
        change(scene, id, p -> after);
    }

    /** O Mestre aceita uma saída criativa. */
    public void accept(UUID sceneId, UUID id) {
        Scene scene = scenes.require(sceneId);
        Puzzle p = require(scene, id);
        if (p.status() == Status.SOLVED) {
            throw new RuleViolationException("Este puzzle já foi resolvido.");
        }
        solve(scene, p.solved(), p.setup().title() + " foi resolvido.");
    }

    private void solve(Scene scene, Puzzle solved, String message) {
        Prop door = scene.getProps().stream()
                .filter(p -> p.id().equals(solved.setup().propId()) && p.type() == Prop.Type.PORTA && !p.open()).findFirst().orElse(null);
        chronicle.recordPuzzles(scene, message + (door == null ? "" : " A porta se abriu."));
        change(scene, solved.id(), p -> solved);
        if (door != null) {
            scene.setScenery(scene.getWalls(), scene.getProps().stream().map(p -> p == door ? p.opened() : p).toList());
        }
    }

    public void hint(UUID sceneId, UUID id) {
        Scene scene = scenes.require(sceneId);
        Puzzle p = require(scene, id);
        requireOpen(p);
        if (p.hintsRevealed() >= p.setup().hints().size()) {
            throw new RuleViolationException("Todas as dicas já foram dadas.");
        }
        chronicle.recordPuzzles(scene, p.setup().title() + ": uma dica foi revelada.");
        change(scene, id, x -> x.hinting(x.hintsRevealed() + 1));
    }

    /** Um puzzle por vez na tela dos jogadores. */
    public void show(UUID sceneId, UUID id, boolean shown) {
        Scene scene = scenes.require(sceneId);
        require(scene, id);
        scene.setPuzzles(scene.getPuzzles().stream().map(p -> p.showing(shown && p.id().equals(id))).toList());
    }

    public void reset(UUID sceneId, UUID id) {
        Scene scene = scenes.require(sceneId);
        Puzzle before = require(scene, id);
        chronicle.recordPuzzles(scene, before.setup().title() + " recomeçou.");
        change(scene, id, p -> fresh(id, scene, p.setup()).showing(p.shown()));
    }

    private Puzzle fresh(UUID id, Scene scene, PuzzleSetup setup) {
        if (setup.problem() != null) {
            throw new RuleViolationException(setup.problem());
        }
        if (setup.propId() != null && scene.getProps().stream().noneMatch(p -> p.id().equals(setup.propId()))) {
            throw new RuleViolationException("A porta ligada ao puzzle não está mais no mapa.");
        }
        assets.requireExists(setup.imageAssetId());
        return Puzzle.of(id, setup, setup.kind() == Kind.LUZES ? scrambled(setup.size()) : List.of());
    }

    /** Embaralha a partir do painel aceso, só com movimentos do jogo: assim sempre tem solução. */
    private List<Integer> scrambled(int size) {
        int cells = size * size;
        List<Integer> lit;
        do {
            lit = IntStream.range(0, cells).boxed().toList();
            for (int i = 0; i < cells; i++) {
                lit = random.nextBoolean() ? Puzzle.toggled(size, lit, i) : lit;
            }
        } while (lit.size() == cells);
        return lit;
    }

    private static void requireOpen(Puzzle p) {
        if (p.status() != Status.OPEN) {
            throw new RuleViolationException(p.status() == Status.SOLVED ? "Este puzzle já foi resolvido."
                    : "As tentativas acabaram. Recomece o puzzle para tentar de novo.");
        }
    }

    private static Puzzle require(Scene scene, UUID id) {
        return scene.getPuzzles().stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException("Puzzle não encontrado nesta cena."));
    }

    private static void change(Scene scene, UUID id, UnaryOperator<Puzzle> change) {
        require(scene, id);
        scene.setPuzzles(scene.getPuzzles().stream().map(p -> p.id().equals(id) ? change.apply(p) : p).toList());
    }
}
