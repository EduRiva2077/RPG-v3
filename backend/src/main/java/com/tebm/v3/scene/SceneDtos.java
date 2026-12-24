package com.tebm.v3.scene;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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

    public record SceneResponse(
            UUID id,
            UUID campaignId,
            String name,
            UUID mapAssetId,
            Scene.Terrain terrain,
            double widthM,
            double heightM,
            boolean gridEnabled,
            int round,
            UUID activeTokenId
    ) {
        public static SceneResponse from(Scene s) {
            return new SceneResponse(s.getId(), s.getCampaignId(), s.getName(), s.getMapAssetId(), s.getTerrain(),
                    s.getWidthM(), s.getHeightM(), s.isGridEnabled(), s.getRound(), s.getActiveTokenId());
        }
    }
}
