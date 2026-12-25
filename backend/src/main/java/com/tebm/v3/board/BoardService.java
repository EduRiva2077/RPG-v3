package com.tebm.v3.board;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardDtos.ChronicleResponse;
import com.tebm.v3.board.BoardDtos.DisplayResponse;
import com.tebm.v3.board.BoardDtos.DisplayToken;
import com.tebm.v3.chronicle.ChronicleEntry;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.combat.TurnOrder;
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
import java.util.UUID;

/** Só leitura: monta a visão da mesa a partir dos domínios. */
@Service
@Transactional(readOnly = true)
public class BoardService {

    private final SceneRepository scenes;
    private final TokenRepository tokens;
    private final ChronicleService chronicle;

    public BoardService(SceneRepository scenes, TokenRepository tokens, ChronicleService chronicle) {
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
                !entries.isEmpty() && entries.getFirst().isUndoable());
    }

    /** A cena que o Mestre escolheu mostrar; null antes da primeira. */
    public DisplayResponse display() {
        return scenes.findFirstByPresentedAtNotNullOrderByPresentedAtDesc().map(this::display).orElse(null);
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
                TurnOrder.of(visible).stream().map(Token::getId).toList());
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
