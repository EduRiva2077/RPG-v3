package com.tebm.v3.oracle;

import com.tebm.v3.campaign.CampaignService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Consulta aos livros e às decisões da campanha. Cita trechos com a página e nunca escreve regra nova:
 * sem texto que sustente a pergunta, a resposta é NOT_FOUND.
 */
@Service
public class OracleService {

    public enum Verdict { CAMPAIGN_RULE, RULE_FOUND, RELATED, NOT_FOUND }

    public record Passage(String source, String chapter, String title, String text, int page) {
    }

    public record RulingResponse(UUID id, String title, String ruling) {
        static RulingResponse from(Ruling r) {
            return new RulingResponse(r.getId(), r.getTitle(), r.getRuling());
        }
    }

    public record Answer(Verdict verdict, List<RulingResponse> rulings, List<Passage> passages) {
    }

    private static final double FOUND = 0.8;
    private static final double RELATED = 0.45;

    private final RuleIndex index;
    private final RulingRepository rulings;
    private final CampaignService campaigns;

    OracleService(RuleIndex index, RulingRepository rulings, CampaignService campaigns) {
        this.index = index;
        this.rulings = rulings;
        this.campaigns = campaigns;
    }

    /** false enquanto os livros ainda estão sendo indexados, logo depois de iniciar. */
    public boolean isReady() {
        return index.isReady();
    }

    @Transactional(readOnly = true)
    public Answer ask(UUID campaignId, String question) {
        boolean divine = campaigns.get(campaignId).divineRules();
        Set<String> query = new HashSet<>(RuleIndex.terms(question));
        if (query.isEmpty()) {
            return new Answer(Verdict.NOT_FOUND, List.of(), List.of());
        }
        List<RulingResponse> decisions = rulings.findByCampaignIdOrderByCreatedAtDesc(campaignId).stream()
                .filter(r -> {
                    Set<String> words = new HashSet<>(RuleIndex.terms(r.getTitle() + " " + r.getRuling()));
                    long shared = query.stream().filter(words::contains).count();
                    return shared >= Math.max(1, Math.ceil(query.size() * 0.5));
                }).map(RulingResponse::from).toList();
        List<RuleIndex.Hit> hits = index.search(question, 6, divine).stream()
                .filter(h -> h.coverage() >= RELATED).toList();
        Verdict verdict = !decisions.isEmpty() ? Verdict.CAMPAIGN_RULE
                : hits.isEmpty() ? Verdict.NOT_FOUND
                : hits.getFirst().coverage() >= FOUND ? Verdict.RULE_FOUND : Verdict.RELATED;
        return new Answer(verdict, decisions, hits.stream().map(RuleIndex.Hit::document)
                .map(d -> new Passage(d.source(), d.chapter(), d.title(), d.text(), d.page())).toList());
    }

    @Transactional(readOnly = true)
    public List<RulingResponse> rulings(UUID campaignId) {
        return rulings.findByCampaignIdOrderByCreatedAtDesc(campaignId).stream().map(RulingResponse::from).toList();
    }

    @Transactional
    public RulingResponse register(UUID campaignId, String title, String ruling) {
        campaigns.get(campaignId);
        return RulingResponse.from(rulings.save(new Ruling(campaignId, title, ruling)));
    }

    @Transactional
    public void forget(UUID campaignId, UUID rulingId) {
        rulings.deleteByIdAndCampaignId(rulingId, campaignId);
    }
}
