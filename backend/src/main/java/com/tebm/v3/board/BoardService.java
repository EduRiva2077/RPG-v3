package com.tebm.v3.board;

import com.tebm.v3.board.BoardDtos.BoardResponse;
import com.tebm.v3.board.BoardDtos.ChronicleResponse;
import com.tebm.v3.board.BoardDtos.DisplayResponse;
import com.tebm.v3.board.BoardDtos.DisplayToken;
import com.tebm.v3.chronicle.ChronicleEntry;
import com.tebm.v3.chronicle.ChronicleService;
import com.tebm.v3.combat.TurnOrder;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import com.tebm.v3.scene.SceneRepository;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenDtos.TokenResponse;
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
                SceneResponse.from(scene),
                all.stream().map(TokenResponse::from).toList(),
                TurnOrder.of(all).stream().map(Token::getId).toList(),
                entries.stream().map(ChronicleResponse::from).toList(),
                !entries.isEmpty() && entries.getFirst().isUndoable());
    }

    public DisplayResponse display(UUID sceneId) {
        Scene s = scenes.require(sceneId);
        List<Token> visible = tokens.findBySceneIdOrderByCreatedAt(sceneId).stream()
                .filter(t -> !t.isHidden()).toList();
        UUID active = visible.stream().map(Token::getId)
                .filter(id -> id.equals(s.getActiveTokenId())).findFirst().orElse(null);
        return new DisplayResponse(s.getName(), s.getMapAssetId(), s.getTerrain(), s.getWidthM(), s.getHeightM(),
                s.isGridEnabled(), s.getRound(), active,
                visible.stream().map(DisplayToken::from).toList(),
                TurnOrder.of(visible).stream().map(Token::getId).toList());
    }
}
