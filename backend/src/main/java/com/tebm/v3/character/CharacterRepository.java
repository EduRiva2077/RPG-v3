package com.tebm.v3.character;

import com.tebm.v3.common.NotFoundException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CharacterRepository extends JpaRepository<PlayerCharacter, UUID> {

    List<PlayerCharacter> findByCampaignIdOrderByCreatedAt(UUID campaignId);

    default PlayerCharacter require(UUID id) {
        return findById(id).orElseThrow(() -> new NotFoundException("Personagem não encontrado."));
    }
}
