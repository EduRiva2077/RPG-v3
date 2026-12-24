package com.tebm.v3.token;

import com.tebm.v3.common.NotFoundException;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TokenRepository extends JpaRepository<Token, UUID> {

    List<Token> findBySceneIdOrderByCreatedAt(UUID sceneId);

    Optional<Token> findByIdAndSceneId(UUID id, UUID sceneId);

    void deleteBySceneId(UUID sceneId);

    default Token require(UUID sceneId, UUID tokenId) {
        return findByIdAndSceneId(tokenId, sceneId)
                .orElseThrow(() -> new NotFoundException("Token não encontrado nesta cena."));
    }
}
