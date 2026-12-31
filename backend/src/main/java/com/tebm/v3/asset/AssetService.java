package com.tebm.v3.asset;

import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class AssetService {

    public record StoredAsset(String contentType, Resource content) {
    }

    private static final int MAX_SIDE = 8192;

    private final AssetRepository repository;
    private final Path directory;

    public AssetService(AssetRepository repository, @Value("${tebm.assets-dir}") Path directory) {
        this.repository = repository;
        this.directory = directory;
    }

    public UUID store(byte[] bytes) {
        ImageHeader image = ImageHeader.read(bytes).orElseThrow(
                () -> new RuleViolationException("Envie uma imagem PNG, JPEG ou WebP inteira."));
        if (image.width() > MAX_SIDE || image.height() > MAX_SIDE) {
            throw new RuleViolationException("A imagem tem " + image.width() + " × " + image.height() + " pixels. Reduza para no máximo "
                    + MAX_SIDE + " de cada lado: placas de vídeo integradas não abrem maiores.");
        }
        Asset asset = Asset.create(image.contentType(), bytes.length);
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
}
