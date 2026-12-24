package com.tebm.v3.campaign;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class CampaignDtos {

    private CampaignDtos() {
    }

    public record CreateCampaignRequest(@NotBlank @Size(max = 120) String name) {
    }

    public record CampaignResponse(UUID id, String name, Instant createdAt, Instant updatedAt) {
        static CampaignResponse from(Campaign campaign) {
            return new CampaignResponse(
                    campaign.getId(), campaign.getName(), campaign.getCreatedAt(), campaign.getUpdatedAt());
        }
    }
}
