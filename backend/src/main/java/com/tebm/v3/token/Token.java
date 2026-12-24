package com.tebm.v3.token;

import com.tebm.v3.token.TokenDtos.TokenRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "tokens")
public class Token {

    @Id
    private UUID id;

    @Column(name = "scene_id", nullable = false)
    private UUID sceneId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 120)
    private String subtitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TokenKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "creature_size", nullable = false, length = 20)
    private CreatureSize size;

    @Column(nullable = false, length = 20)
    private String icon;

    @Column(name = "image_asset_id")
    private UUID imageAssetId;

    /** Centro do token, em metros a partir do canto superior esquerdo do mapa. */
    @Column(nullable = false)
    private double x;

    @Column(nullable = false)
    private double y;

    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "hit_points", nullable = false)
    private int hitPoints;

    @Column(name = "max_hit_points", nullable = false)
    private int maxHitPoints;

    @Column(name = "armor_class", nullable = false)
    private int armorClass;

    @Column(name = "speed_m", nullable = false)
    private double speedM;

    @Column(name = "movement_used_m", nullable = false)
    private double movementUsedM;

    private Integer initiative;

    @Convert(converter = ConditionSetConverter.class)
    @Column(nullable = false, length = 400)
    private Set<Condition> conditions = Set.of();

    @Embedded
    private AbilityScores abilities;

    @Column(length = 4000)
    private String notes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Token() {
    }

    static Token create(UUID sceneId, TokenRequest request) {
        Token token = new Token();
        token.id = UUID.randomUUID();
        token.sceneId = sceneId;
        token.createdAt = Instant.now();
        token.hitPoints = request.maxHitPoints();
        token.edit(request);
        return token;
    }

    /** Ficha preenchida pelo Mestre; não mexe em posição, turno nem condições. */
    void edit(TokenRequest r) {
        name = r.name().trim();
        subtitle = r.subtitle();
        kind = r.kind();
        size = r.size();
        icon = r.icon();
        imageAssetId = r.imageAssetId();
        hidden = r.hidden();
        maxHitPoints = r.maxHitPoints();
        hitPoints = Math.min(hitPoints, maxHitPoints);
        armorClass = r.armorClass();
        speedM = r.speedM();
        initiative = r.initiative();
        abilities = r.abilities();
        notes = r.notes();
    }

    public void moveTo(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public void setMovementUsedM(double movementUsedM) {
        this.movementUsedM = movementUsedM;
    }

    public void setHitPoints(int hitPoints) {
        this.hitPoints = Math.max(0, Math.min(maxHitPoints, hitPoints));
    }

    public void setConditions(Set<Condition> conditions) {
        this.conditions = Set.copyOf(conditions);
    }

    public void setInitiative(Integer initiative) {
        this.initiative = initiative;
    }

    /** Monstros caídos a 0 PV viram cenário; personagens ainda ocupam espaço e têm turno. */
    public boolean isOutOfFight() {
        return hitPoints == 0 && kind != TokenKind.PLAYER;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSceneId() {
        return sceneId;
    }

    public String getName() {
        return name;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public TokenKind getKind() {
        return kind;
    }

    public CreatureSize getSize() {
        return size;
    }

    public String getIcon() {
        return icon;
    }

    public UUID getImageAssetId() {
        return imageAssetId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public boolean isHidden() {
        return hidden;
    }

    public int getHitPoints() {
        return hitPoints;
    }

    public int getMaxHitPoints() {
        return maxHitPoints;
    }

    public int getArmorClass() {
        return armorClass;
    }

    public double getSpeedM() {
        return speedM;
    }

    public double getMovementUsedM() {
        return movementUsedM;
    }

    public Integer getInitiative() {
        return initiative;
    }

    public Set<Condition> getConditions() {
        return conditions;
    }

    public AbilityScores getAbilities() {
        return abilities;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
