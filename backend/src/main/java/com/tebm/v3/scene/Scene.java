package com.tebm.v3.scene;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scenes")
public class Scene {

    /** Piso desenhado pelo frontend quando a cena não tem imagem de mapa. */
    public enum Terrain { STONE, FOREST, PARCHMENT }

    @Id
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "map_asset_id")
    private UUID mapAssetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Terrain terrain;

    @Column(name = "width_m", nullable = false)
    private double widthM;

    @Column(name = "height_m", nullable = false)
    private double heightM;

    @Column(name = "grid_enabled", nullable = false)
    private boolean gridEnabled;

    @Column(name = "round_number", nullable = false)
    private int round;

    @Column(name = "active_token_id")
    private UUID activeTokenId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Scene() {
    }

    static Scene create(UUID campaignId) {
        Scene scene = new Scene();
        scene.id = UUID.randomUUID();
        scene.campaignId = campaignId;
        scene.createdAt = Instant.now();
        return scene;
    }

    void configure(String name, UUID mapAssetId, Terrain terrain, double widthM, double heightM, boolean gridEnabled) {
        this.name = name.trim();
        this.mapAssetId = mapAssetId;
        this.terrain = terrain;
        this.widthM = widthM;
        this.heightM = heightM;
        this.gridEnabled = gridEnabled;
        this.updatedAt = Instant.now();
    }

    /** round 0 e token nulo = fora de combate. */
    public void setTurn(int round, UUID activeTokenId) {
        this.round = round;
        this.activeTokenId = activeTokenId;
    }

    public boolean inCombat() {
        return round > 0;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCampaignId() {
        return campaignId;
    }

    public String getName() {
        return name;
    }

    public UUID getMapAssetId() {
        return mapAssetId;
    }

    public Terrain getTerrain() {
        return terrain;
    }

    public double getWidthM() {
        return widthM;
    }

    public double getHeightM() {
        return heightM;
    }

    public boolean isGridEnabled() {
        return gridEnabled;
    }

    public int getRound() {
        return round;
    }

    public UUID getActiveTokenId() {
        return activeTokenId;
    }
}
