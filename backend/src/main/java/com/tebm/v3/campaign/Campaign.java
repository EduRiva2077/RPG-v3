package com.tebm.v3.campaign;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "campaigns")
public class Campaign {

    @Id
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Regra da casa: Posto Divino, do suplemento Deuses e Divindades. */
    @Column(name = "divine_rules", nullable = false)
    private boolean divineRules;

    protected Campaign() {
    }

    public static Campaign create(String name) {
        Campaign campaign = new Campaign();
        campaign.id = UUID.randomUUID();
        campaign.name = name.trim();
        campaign.createdAt = Instant.now();
        campaign.updatedAt = campaign.createdAt;
        return campaign;
    }

    public void rename(String name) {
        this.name = name.trim();
    }

    public void setDivineRules(boolean divineRules) {
        this.divineRules = divineRules;
    }

    public boolean hasDivineRules() {
        return divineRules;
    }

    public void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
