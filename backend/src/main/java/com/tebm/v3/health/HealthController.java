package com.tebm.v3.health;

import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.oracle.OracleService;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * O estado da mesa em termos que o Mestre entende, sem detalhes internos. O Docker usa /actuator/health/readiness, que o
 * Nginx não publica. O Oráculo nunca impede a mesa de abrir: só avisa que ainda está lendo os livros.
 */
@RestController
public class HealthController {

    public enum Table { UP, DOWN }

    public enum Oracle { READY, LOADING, NO_BOOKS }

    public record HealthResponse(Table status, Oracle oracle) {
    }

    private final HealthEndpoint health;
    private final OracleService oracle;
    private final Compendium books;

    public HealthController(HealthEndpoint health, OracleService oracle, Compendium books) {
        this.health = health;
        this.oracle = oracle;
        this.books = books;
    }

    @GetMapping("/api/health")
    public ResponseEntity<HealthResponse> health() {
        boolean ready = Status.UP.equals(health.healthForPath("readiness").getStatus());
        return ResponseEntity.status(ready ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(new HealthResponse(ready ? Table.UP : Table.DOWN, books.isIncomplete() ? Oracle.NO_BOOKS : oracle.isReady() ? Oracle.READY : Oracle.LOADING));
    }
}
