package com.tebm.v3.chronicle;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChronicleRepository extends JpaRepository<ChronicleEntry, Long> {

    List<ChronicleEntry> findTop60BySceneIdOrderByIdDesc(UUID sceneId);

    Optional<ChronicleEntry> findFirstBySceneIdOrderByIdDesc(UUID sceneId);

    void deleteBySceneId(UUID sceneId);

    @Modifying(flushAutomatically = true)
    @Query("update ChronicleEntry e set e.undoable = false where e.sceneId = :sceneId and e.undoable = true")
    void seal(UUID sceneId);
}
