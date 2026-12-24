package com.tebm.v3.scene;

import com.tebm.v3.common.NotFoundException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SceneRepository extends JpaRepository<Scene, UUID> {

    List<Scene> findByCampaignIdOrderByCreatedAt(UUID campaignId);

    default Scene require(UUID id) {
        return findById(id).orElseThrow(() -> new NotFoundException("Cena não encontrada."));
    }
}
