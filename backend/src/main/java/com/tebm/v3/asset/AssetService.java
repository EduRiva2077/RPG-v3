package com.tebm.v3.asset;

import com.tebm.v3.common.NotFoundException;
import com.tebm.v3.common.RuleViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class AssetService {

    private static final Logger LOG = LoggerFactory.getLogger(AssetService.class);

    public record StoredAsset(String contentType, Resource content) {
    }

    private static final int MAX_SIDE = 8192;
    /** Aberta, a imagem ocupa 4 bytes por pixel na memória de vídeo: 40 milhões já são 160 MB. */
    private static final int MAX_PIXELS = 40_000_000;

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
        if (image.width() * image.height() > MAX_PIXELS) {
            throw new RuleViolationException("A imagem tem " + image.width() + " × " + image.height() + " pixels, mais do que um computador "
                    + "modesto abre bem. Reduza, por exemplo, para " + fitted(image.width(), image.height()) + ".");
        }
        if (!ImageContent.isWhole(bytes, image)) {
            throw new RuleViolationException("A imagem está incompleta ou com defeito. Abra-a em um editor, salve de novo e envie.");
        }
        Asset asset = Asset.create(image.contentType(), bytes.length);
        Path file = directory.resolve(asset.getId().toString());
        boolean stored = false;
        try {
            Files.createDirectories(directory);
            Files.write(file, bytes);
            UUID id = repository.save(asset).getId();
            stored = true;
            return id;
        } catch (IOException e) {
            LOG.warn("Imagem não gravada: {}", e.toString());
            throw new RuleViolationException("Não foi possível gravar a imagem. Confira se há espaço livre no disco e tente de novo.");
        } finally {
            if (!stored) {
                discard(file);
            }
        }
    }

    private static void discard(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOG.warn("Ficou uma imagem sem uso em {}", file);
        }
    }

    /** O maior tamanho de mesma proporção dentro do limite, arredondado para baixo em dezenas. */
    private static String fitted(long width, long height) {
        double scale = Math.sqrt((double) MAX_PIXELS / (width * height));
        return (long) (width * scale) / 10 * 10 + " × " + (long) (height * scale) / 10 * 10;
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
