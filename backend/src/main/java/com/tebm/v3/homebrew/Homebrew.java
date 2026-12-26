package com.tebm.v3.homebrew;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Conteúdo criado para uma campanha; data é o mesmo registro que o compêndio usa, em JSON. */
@Entity
@Table(name = "campaign_homebrew")
class Homebrew {

    enum Kind {
        WEAPON, SPELL, ATTACK, POWER, ITEM, RACE, CLASS, SUBCLASS, BACKGROUND;

        /** As fichas guardam uma cópia destes. */
        boolean copied() {
            return this == ITEM || this == RACE || this == CLASS || this == SUBCLASS;
        }
    }

    @Id
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Kind kind;

    @Column(nullable = false, columnDefinition = "text")
    private String data;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Homebrew() {
    }

    Homebrew(UUID id, UUID campaignId, Kind kind, String data) {
        this.id = id;
        this.campaignId = campaignId;
        this.kind = kind;
        this.data = data;
        this.createdAt = Instant.now();
    }

    void setData(String data) {
        this.data = data;
    }

    UUID getCampaignId() {
        return campaignId;
    }

    Kind getKind() {
        return kind;
    }

    String getData() {
        return data;
    }
}
