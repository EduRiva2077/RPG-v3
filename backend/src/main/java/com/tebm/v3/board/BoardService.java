package com.tebm.v3.board;

import com.tebm.v3.action.ActionDtos.Area;
import com.tebm.v3.board.BoardDtos.Appearance;
import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardDtos.ChronicleResponse;
import com.tebm.v3.board.BoardDtos.DisplayResponse;
import com.tebm.v3.board.BoardDtos.DisplayToken;
import com.tebm.v3.character.CharacterRepository;
import com.tebm.v3.chronicle.ChronicleEntry;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.combat.TurnOrder;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.cue.Cue;
import com.tebm.v3.cue.Cues;
import com.tebm.v3.puzzle.Puzzle;
import com.tebm.v3.puzzle.PuzzleDtos.DisplayPuzzle;
import com.tebm.v3.scene.CellSet;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenDtos.TokenResponse;
import com.tebm.v3.token.TokenKind;
import com.tebm.v3.token.TokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Só leitura: monta a visão da mesa a partir dos domínios. */
@Service
@Transactional(readOnly = true)
public class BoardService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final ChronicleService chronicle;
    private final Cues cues;
    private final CharacterRepository characters;

    public BoardService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle, Cues cues, CharacterRepository characters) {
        this.characters = characters;
        this.cues = cues;
        this.scenes = scenes;
        this.tokens = tokens;
        this.chronicle = chronicle;
    }

    public BoardResponse get(UUID sceneId) {
        Scene scene = scenes.require(sceneId);
        List<Token> all = tokens.findBySceneIdOrderByCreatedAt(sceneId);
        List<ChronicleEntry> entries = chronicle.latest(sceneId);
        return new BoardResponse(
                SceneResponse.from(scene, scenes.isPresented(scene)),
                all.stream().map(TokenResponse::from).toList(),
                TurnOrder.of(all).stream().map(Token::getId).toList(),
                entries.stream().map(ChronicleResponse::from).toList(),
                !entries.isEmpty() && entries.getFirst().isUndoable(), cues.current(sceneId), looks(all));
    }

    /** A cena que o Mestre escolheu mostrar; null antes da primeira. */
    public DisplayResponse display() {
        return scenes.findFirstByPresentedAtNotNullOrderByPresentedAtDesc().map(this::display).orElse(null);
    }

    /** A imagem está na cena que os jogadores veem agora? É tudo o que a porta deles pode entregar. */
    public boolean shows(UUID assetId) {
        DisplayResponse d = display();
        return d != null && Stream.concat(Stream.of(d.mapAssetId(), d.puzzle() == null ? null : d.puzzle().imageAssetId()),
                d.tokens().stream().map(DisplayToken::imageAssetId)).anyMatch(assetId::equals);
    }

    public DisplayResponse display(UUID sceneId) {
        return display(scenes.require(sceneId));
    }

    private DisplayResponse display(Scene s) {
        List<Token> visible = tokens.findBySceneIdOrderByCreatedAt(s.getId()).stream()
                .filter(t -> !t.isHidden() && isOutOfFog(s, t)).toList();
        UUID active = visible.stream().map(Token::getId)
                .filter(id -> id.equals(s.getActiveTokenId())).findFirst().orElse(null);
        return new DisplayResponse(s.getName(), s.getMapAssetId(), s.getTerrain(), s.getWidthM(), s.getHeightM(),
                s.isGridEnabled(), s.isFogEnabled(), s.columns(), s.rows(), s.getRevealed().encode(),
                s.visibleWalls().encode(), s.visibleProps(), s.getRound(), active,
                visible.stream().map(DisplayToken::from).toList(),
                TurnOrder.of(visible).stream().map(Token::getId).toList(), visible(s, visible), looks(visible),
                s.getId(), s.getPlayerView(), s.getPuzzles().stream().filter(Puzzle::shown).findFirst().map(DisplayPuzzle::of).orElse(null),
                s.getHandout());
    }

    private Map<UUID, Appearance> looks(List<Token> shown) {
        Map<UUID, UUID> tokenOf = shown.stream().filter(t -> t.getCharacterId() != null)
                .collect(Collectors.toMap(Token::getCharacterId, Token::getId));
        return characters.findAllById(tokenOf.keySet()).stream()
                .collect(Collectors.toMap(c -> tokenOf.get(c.getId()), c -> Appearance.of(c.outfit())));
    }

    /** A encenação sem o que entregaria um token oculto: nem quem agiu, nem os alvos, nem a área que sai dele. */
    private Cue visible(Scene s, List<Token> visible) {
        Cue cue = cues.current(s.getId());
        if (cue == null) {
            return null;
        }
        Set<UUID> known = visible.stream().map(Token::getId).collect(Collectors.toSet());
        boolean seen = known.contains(cue.actorId());
        List<Cue.Target> targets = cue.targets().stream().filter(t -> known.contains(t.tokenId())).toList();
        Area area = cue.area();
        if (area != null && ((!seen && leavesActor(s, cue)) || !s.isRevealed(square(area.x()), square(area.y())))) {
            area = null;
        }
        return !seen && targets.isEmpty() && area == null ? null
                : new Cue(cue.id(), cue.kind(), seen ? cue.actorId() : null, cue.damageType(), cue.healing(), area, targets);
    }

    private boolean leavesActor(Scene s, Cue cue) {
        Area a = cue.area();
        return a.shape() == Spell.Shape.CONE || a.shape() == Spell.Shape.LINE
                || tokens.findById(cue.actorId()).filter(t -> t.getSceneId().equals(s.getId()))
                .map(t -> Math.hypot(t.getX() - a.x(), t.getY() - a.y()) <= t.getSize().spaceM()).orElse(true);
    }

    /** O grupo sabe onde está; os outros só aparecem com algum quadrado revelado. */
    private static boolean isOutOfFog(Scene scene, Token token) {
        if (!scene.isFogEnabled() || token.getKind() == TokenKind.PLAYER) {
            return true;
        }
        double half = token.getSize().spaceM() / 2 - 0.01;
        for (int r = square(token.getY() - half); r <= square(token.getY() + half); r++) {
            for (int c = square(token.getX() - half); c <= square(token.getX() + half); c++) {
                if (scene.isRevealed(c, r)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int square(double metres) {
        return Math.max(0, (int) Math.floor(metres / CellSet.SQUARE_M));
    }
}
