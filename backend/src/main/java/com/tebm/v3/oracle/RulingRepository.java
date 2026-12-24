package com.tebm.v3.oracle;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface RulingRepository extends JpaRepository<Ruling, UUID> {

    List<Ruling> findByCampaignIdOrderByCreatedAtDesc(UUID campaignId);

    void deleteByIdAndCampaignId(UUID id, UUID campaignId);
}
