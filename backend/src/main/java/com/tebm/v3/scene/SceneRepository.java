package com.tebm.v3.scene;

import com.tebm.v3.common.NotFoundException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SceneRepository extends JpaRepository<Scene, UUID> {

    List<Scene> findByCampaignIdOrderByCreatedAt(UUID campaignId);

    Optional<Scene> findFirstByPresentedAtNotNullOrderByPresentedAtDesc();

    default boolean isPresented(Scene scene) {
        return findFirstByPresentedAtNotNullOrderByPresentedAtDesc()
                .filter(s -> s.getId().equals(scene.getId())).isPresent();
    }

    default Scene require(UUID id) {
        return findById(id).orElseThrow(() -> new NotFoundException("Cena não encontrada."));
    }
}
