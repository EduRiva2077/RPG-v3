package com.tebm.v3.campaign;

import com.tebm.v3.campaign.CampaignDtos.CampaignResponse;
import com.tebm.v3.campaign.CampaignDtos.CreateCampaignRequest;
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
    public CampaignResponse create(CreateCampaignRequest request) {
        return CampaignResponse.from(repository.save(Campaign.create(request.name())));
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
