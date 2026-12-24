package com.tebm.v3.chronicle;

import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.ConditionSetConverter;
import com.tebm.v3.token.Token;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Uma linha da Crônica, com o estado anterior necessário para desfazê-la. */
@Entity
@Table(name = "chronicle_entries")
public class ChronicleEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scene_id", nullable = false)
    private UUID sceneId;

    @Column(name = "round_number", nullable = false)
    private int round;

    @Column(nullable = false, length = 300)
    private String message;

    @Column(nullable = false)
    private boolean undoable;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "prev_round", nullable = false)
    private int prevRound;

    @Column(name = "prev_active_token_id")
    private UUID prevActiveTokenId;

    @Column(name = "token_id")
    private UUID tokenId;

    @Column(name = "prev_x")
    private Double prevX;

    @Column(name = "prev_y")
    private Double prevY;

    @Column(name = "prev_movement_used_m")
    private Double prevMovementUsedM;

    @Column(name = "prev_hit_points")
    private Integer prevHitPoints;

    @Convert(converter = ConditionSetConverter.class)
    @Column(name = "prev_conditions", length = 400)
    private Set<Condition> prevConditions;

    protected ChronicleEntry() {
    }

    static ChronicleEntry before(Scene scene, Token token, int round, String message) {
        ChronicleEntry e = new ChronicleEntry();
        e.sceneId = scene.getId();
        e.round = round;
        e.message = message;
        e.undoable = true;
        e.createdAt = Instant.now();
        e.prevRound = scene.getRound();
        e.prevActiveTokenId = scene.getActiveTokenId();
        if (token != null) {
            e.tokenId = token.getId();
            e.prevX = token.getX();
            e.prevY = token.getY();
            e.prevMovementUsedM = token.getMovementUsedM();
            e.prevHitPoints = token.getHitPoints();
            e.prevConditions = token.getConditions();
        }
        return e;
    }

    void restore(Scene scene, Token token) {
        scene.setTurn(prevRound, prevActiveTokenId);
        if (token != null) {
            token.moveTo(prevX, prevY);
            token.setMovementUsedM(prevMovementUsedM);
            token.setHitPoints(prevHitPoints);
            token.setConditions(prevConditions);
        }
    }

    public Long getId() {
        return id;
    }

    public int getRound() {
        return round;
    }

    public String getMessage() {
        return message;
    }

    public boolean isUndoable() {
        return undoable;
    }

    public UUID getTokenId() {
        return tokenId;
    }
}
