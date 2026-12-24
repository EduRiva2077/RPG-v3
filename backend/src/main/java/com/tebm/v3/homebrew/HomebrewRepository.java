package com.tebm.v3.homebrew;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface HomebrewRepository extends JpaRepository<Homebrew, UUID> {

    List<Homebrew> findByCampaignIdOrderByCreatedAt(UUID campaignId);
}
