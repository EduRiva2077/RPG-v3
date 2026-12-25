package com.tebm.v3.campaign;

import com.tebm.v3.campaign.CampaignDtos.CampaignResponse;
import com.tebm.v3.campaign.CampaignDtos.CampaignRequest;
import com.tebm.v3.common.NotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CampaignService {

    private final CampaignRepository repository;

    public CampaignService(CampaignRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> list() {
        return repository.findAll(Sort.by(Sort.Direction.DESC, "updatedAt")).stream()
                .map(CampaignResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CampaignResponse get(UUID id) {
        return CampaignResponse.from(require(id));
    }

    @Transactional
    public CampaignResponse create(CampaignRequest request) {
        return CampaignResponse.from(repository.save(edited(Campaign.create(request.name()), request)));
    }

    @Transactional
    public CampaignResponse rename(UUID id, CampaignRequest request) {
        Campaign campaign = require(id);
        campaign.rename(request.name());
        return CampaignResponse.from(edited(campaign, request));
    }

    private static Campaign edited(Campaign campaign, CampaignRequest request) {
        if (request.divineRules() != null) {
            campaign.setDivineRules(request.divineRules());
        }
        return campaign;
    }

    /** Cenas, fichas, forja e decisões do Oráculo saem junto: o banco apaga em cascata. */
    @Transactional
    public void delete(UUID id) {
        repository.delete(require(id));
    }

    /** Marca a campanha como usada agora; ela sobe para o topo do lobby. */
    @Transactional
    public void touch(UUID id) {
        require(id).touch();
    }

    private Campaign require(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Campanha não encontrada."));
    }
}
