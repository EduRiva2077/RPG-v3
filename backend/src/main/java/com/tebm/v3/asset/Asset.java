package com.tebm.v3.asset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Metadados de uma imagem enviada. O conteúdo fica no volume de assets, com o id como nome. */
@Entity
@Table(name = "assets")
public class Asset {

    @Id
    private UUID id;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Asset() {
    }

    static Asset create(String contentType, long sizeBytes) {
        Asset asset = new Asset();
        asset.id = UUID.randomUUID();
        asset.contentType = contentType;
        asset.sizeBytes = sizeBytes;
        asset.createdAt = Instant.now();
        return asset;
    }

    public UUID getId() {
        return id;
    }

    public String getContentType() {
        return contentType;
    }
}
