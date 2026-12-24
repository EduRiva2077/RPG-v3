package com.tebm.v3.chronicle;

import com.fasterxml.jackson.core.type.TypeReference;
import com.tebm.v3.common.JsonColumn;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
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

    @Column(nullable = false, length = 600)
    private String message;

    @Column(nullable = false)
    private boolean undoable;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Convert(converter = PreviousStateColumn.class)
    @Column(name = "previous_state", nullable = false, columnDefinition = "text")
    private PreviousState previous;

    protected ChronicleEntry() {
    }

    ChronicleEntry(UUID sceneId, int round, String message, PreviousState previous) {
        this.sceneId = sceneId;
        this.round = round;
        this.message = message.length() > 600 ? message.substring(0, 599) + "…" : message;
        this.previous = previous;
        this.undoable = true;
        this.createdAt = Instant.now();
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

    PreviousState getPrevious() {
        return previous;
    }

    @Converter
    static class PreviousStateColumn extends JsonColumn<PreviousState> {
        PreviousStateColumn() {
            super(new TypeReference<>() { });
        }
    }
}
