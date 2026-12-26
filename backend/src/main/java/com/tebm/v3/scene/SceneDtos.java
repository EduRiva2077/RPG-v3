package com.tebm.v3.scene;

import com.tebm.v3.puzzle.Puzzle;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class SceneDtos {

    private SceneDtos() {
    }

    public record SceneRequest(
            @NotBlank @Size(max = 120) String name,
            UUID mapAssetId,
            @NotNull Scene.Terrain terrain,
            @DecimalMin("6") @DecimalMax("300") double widthM,
            @DecimalMin("6") @DecimalMax("300") double heightM,
            boolean gridEnabled
    ) {
    }

    public enum Layer { FOG, DIFFICULT, WALL }

    /** Pinta quadrados. Na névoa, on significa revelado; everything ignora a lista e vale para o mapa todo. */
    public record PaintRequest(@NotNull Layer layer, boolean on, boolean everything,
                               @NotNull @Size(max = 40000) List<@NotNull Integer> cells) {
    }

    /** Cria ou muda um objeto; open abre uma porta. */
    public record PropRequest(@NotNull Prop.Type type, @DecimalMin("0") @DecimalMax("300") double x,
                              @DecimalMin("0") @DecimalMax("300") double y, @Min(0) @Max(359) int angle, boolean open) {
    }

    public record PropTypeResponse(Prop.Type id, String label, boolean solid) {
    }

    public record FogRequest(boolean enabled) {
    }

    public record SceneResponse(
            UUID id,
            UUID campaignId,
            String name,
            UUID mapAssetId,
            Scene.Terrain terrain,
            double widthM,
            double heightM,
            boolean gridEnabled,
            boolean fogEnabled,
            int columns,
            int rows,
            String revealed,
            String difficult,
            String walls,
            List<Prop> props,
            boolean presented,
            /* com as soluções: só para o Mestre */ List<Puzzle> puzzles,
            PlayerView playerView,
            Handout handout,
            /* Há uma entrega de XP que ainda pode ser desfeita */ boolean experienceAwarded,
            int round,
            UUID activeTokenId
    ) {
        public static SceneResponse from(Scene s, boolean presented) {
            return new SceneResponse(s.getId(), s.getCampaignId(), s.getName(), s.getMapAssetId(), s.getTerrain(),
                    s.getWidthM(), s.getHeightM(), s.isGridEnabled(), s.isFogEnabled(), s.columns(),
                    s.rows(), s.getRevealed().encode(), s.getDifficult().encode(),
                    s.getWalls().encode(), s.getProps(), presented, s.getPuzzles(), s.getPlayerView(), s.getHandout(), s.getLastAward() != null, s.getRound(), s.getActiveTokenId());
        }
    }
}
