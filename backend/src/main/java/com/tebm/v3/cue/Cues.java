package com.tebm.v3.cue;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Guarda só em memória a última encenação de cada cena: ela vale por alguns segundos e não faz falta num reinício. */
@Component
public class Cues {

    /** Folga para a tela dos jogadores, que consulta a mesa a cada segundo. */
    private static final Duration LIFE = Duration.ofSeconds(8);

    private record Entry(Cue cue, Instant at) {
    }

    private final Map<UUID, Entry> last = new ConcurrentHashMap<>();

    public void play(UUID sceneId, Cue cue) {
        last.put(sceneId, new Entry(cue, Instant.now()));
    }

    /** null quando não há nada recente. */
    public Cue current(UUID sceneId) {
        Entry e = last.get(sceneId);
        return e == null || e.at().plus(LIFE).isBefore(Instant.now()) ? null : e.cue();
    }

    public void clear(UUID sceneId) {
        last.remove(sceneId);
    }
}
