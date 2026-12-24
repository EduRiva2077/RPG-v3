package com.tebm.v3.oracle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Decisão do Mestre que passa a valer como regra desta campanha. */
@Entity
@Table(name = "campaign_rulings")
public class Ruling {

    @Id
    private UUID id;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 4000)
    private String ruling;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Ruling() {
    }

    Ruling(UUID campaignId, String title, String ruling) {
        this.id = UUID.randomUUID();
        this.campaignId = campaignId;
        this.title = title.trim();
        this.ruling = ruling.trim();
        this.createdAt = Instant.now();
    }

    UUID getId() {
        return id;
    }

    String getTitle() {
        return title;
    }

    String getRuling() {
        return ruling;
    }
}
