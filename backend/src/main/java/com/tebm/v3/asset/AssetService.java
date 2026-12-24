package com.tebm.v3.asset;

import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

@Service
public class AssetService {

    public record StoredAsset(String contentType, Resource content) {
    }

    private final AssetRepository repository;
    private final Path directory;

    public AssetService(AssetRepository repository, @Value("${tebm.assets-dir}") Path directory) {
        this.repository = repository;
        this.directory = directory;
    }

    public UUID store(byte[] bytes) {
        String contentType = detectImageType(bytes).orElseThrow(
                () -> new RuleViolationException("Envie uma imagem PNG, JPEG ou WebP."));
        Asset asset = Asset.create(contentType, bytes.length);
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(asset.getId().toString()), bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return repository.save(asset).getId();
    }

    public StoredAsset load(UUID id) {
        Asset asset = repository.findById(id).orElseThrow(() -> new NotFoundException("Imagem não encontrada."));
        Resource content = new FileSystemResource(directory.resolve(id.toString()));
        if (!content.exists()) {
            throw new NotFoundException("O arquivo da imagem não está mais no disco.");
        }
        return new StoredAsset(asset.getContentType(), content);
    }

    public void requireExists(UUID id) {
        if (id != null && !repository.existsById(id)) {
            throw new NotFoundException("Imagem não encontrada.");
        }
    }

    /** Olha os bytes, não o nome nem o tipo declarado: assim SVG/HTML nunca são servidos como imagem. */
    static Optional<String> detectImageType(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return Optional.of("image/png");
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        if (b.length >= 12
                && new String(b, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return Optional.of("image/webp");
        }
        return Optional.empty();
    }
}
