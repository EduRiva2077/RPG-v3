package com.tebm.v3.health;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Sem a pasta de imagens a mesa abre, mas mapas somem e envios falham. */
@Component("assets")
class AssetsHealthIndicator implements HealthIndicator {

    private final Path directory;

    AssetsHealthIndicator(@Value("${tebm.assets-dir}") Path directory) {
        this.directory = directory;
    }

    @Override
    public Health health() {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            return Health.down(e).build();
        }
        return Files.isWritable(directory) ? Health.up().build() : Health.down().build();
    }
}
