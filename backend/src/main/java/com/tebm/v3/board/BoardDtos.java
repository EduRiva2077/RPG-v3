package com.tebm.v3.board;

import com.tebm.v3.character.Armor;
import com.tebm.v3.character.CharacterSheet;
import com.tebm.v3.item.ItemArmor;
import com.tebm.v3.puzzle.PuzzleDtos.DisplayPuzzle;
import com.tebm.v3.scene.Handout;
import com.tebm.v3.scene.PlayerView;
import com.tebm.v3.scene.Prop;
import com.tebm.v3.chronicle.ChronicleEntry;
import com.tebm.v3.cue.Cue;
import com.tebm.v3.scene.Scene.Terrain;
import com.tebm.v3.scene.SceneDtos.SceneResponse;
import com.tebm.v3.token.CreatureSize;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenDtos.ConditionResponse;
import com.tebm.v3.token.TokenDtos.TokenResponse;
import com.tebm.v3.token.TokenKind;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class BoardDtos {

    private BoardDtos() {
    }

    public record ChronicleResponse(Long id, int round, String message) {
        static ChronicleResponse from(ChronicleEntry e) {
            return new ChronicleResponse(e.getId(), e.getRound(), e.getMessage());
        }
    }

    /** Estado completo da mesa para o Mestre. Todo comando devolve isto. */
    public record BoardResponse(SceneResponse scene, List<TokenResponse> tokens, List<UUID> turnOrder,
                                List<ChronicleResponse> chronicle, boolean canUndo, Cue cue, Map<UUID, Appearance> looks) {
    }

    /** O que os jogadores podem ver na TV: sem tokens ocultos, fichas ou PV exatos dos inimigos. */
    public record DisplayResponse(String sceneName, UUID mapAssetId, Terrain terrain, double widthM, double heightM,
                                  boolean gridEnabled, boolean fogEnabled, int columns, int rows, String revealed, String walls, List<Prop> props, int round, UUID activeTokenId,
                                  List<DisplayToken> tokens, List<UUID> turnOrder, Cue cue, Map<UUID, Appearance> looks,
                                  UUID sceneId, PlayerView view, DisplayPuzzle puzzle, Handout handout) {
    }

    /** O que se vê de um personagem: raça, classe e antecedente em text, e o que está equipado. */
    public record Appearance(String text, String weapon, Armor armor, boolean shield) {
        static Appearance of(CharacterSheet s) {
            String text = Stream.of(s.raceLabel(),
                            s.traits() == null ? null : s.traits().label(), s.background())
                    .filter(Objects::nonNull).collect(Collectors.joining(", "));
            return new Appearance(text, s.weapons() == null || s.weapons().isEmpty() ? null : s.weapons().getFirst(), look(s.wornArmor()), s.shield());
        }

        /** A armadura do livro mais parecida, para vestir a miniatura. */
        private static Armor look(ItemArmor worn) {
            return worn == null ? Armor.NENHUMA : Arrays.stream(Armor.values()).filter(a -> a.proficiency() == worn.type())
                    .min(Comparator.comparingInt(a -> Math.abs(a.base() - worn.base()))).orElse(Armor.NENHUMA);
        }
    }

    public record DisplayToken(UUID id, String name, TokenKind kind, CreatureSize size, double spaceM, String icon,
                               UUID imageAssetId, double x, double y, boolean defeated,
                               Integer hitPoints, Integer maxHitPoints, List<ConditionResponse> conditions) {
        static DisplayToken from(Token t) {
            TokenResponse r = TokenResponse.from(t);
            boolean enemy = t.getKind() == TokenKind.ENEMY;
            return new DisplayToken(r.id(), r.name(), r.kind(), r.size(), r.spaceM(), r.icon(), r.imageAssetId(),
                    r.x(), r.y(), r.defeated(), enemy ? null : r.hitPoints(), enemy ? null : r.maxHitPoints(),
                    r.conditions());
        }
    }
}
