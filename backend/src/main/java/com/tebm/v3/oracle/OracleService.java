package com.tebm.v3.oracle;

import com.tebm.v3.campaign.CampaignService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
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

    /** similar são decisões sobre assunto parecido: aparecem à parte e nunca como resposta. */
    public record Answer(Verdict verdict, List<RulingResponse> rulings, List<RulingResponse> similar, List<Passage> passages) {
    }

    private static final double FOUND = 0.8;
    private static final double RELATED = 0.45;
    /** Abaixo disto o título do trecho é sobre outra coisa: pode ajudar, mas não é a regra perguntada. */
    private static final double FOCUSED = 0.6;
    /** A decisão responde quando cobre a pergunta e a pergunta cobre o título dela. */
    private static final double DECIDED = 0.75;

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
        if (RuleIndex.terms(question).isEmpty()) {
            return new Answer(Verdict.NOT_FOUND, List.of(), List.of(), List.of());
        }
        List<RulingResponse> decisions = new ArrayList<>();
        List<RulingResponse> similar = new ArrayList<>();
        for (Ruling r : rulings.findByCampaignIdOrderByCreatedAtDesc(campaignId)) {
            double answered = index.shared(question, r.getTitle() + " " + r.getRuling());
            if (answered >= DECIDED && index.shared(r.getTitle(), question) >= DECIDED) {
                decisions.add(RulingResponse.from(r));
            } else if (answered >= RELATED) {
                similar.add(RulingResponse.from(r));
            }
        }
        List<RuleIndex.Hit> hits = index.search(question, 6, divine).stream()
                .filter(h -> h.coverage() >= RELATED).toList();
        Verdict verdict = !decisions.isEmpty() ? Verdict.CAMPAIGN_RULE
                : hits.isEmpty() ? similar.isEmpty() ? Verdict.NOT_FOUND : Verdict.RELATED
                : hits.getFirst().coverage() >= FOUND && hits.getFirst().focus() >= FOCUSED ? Verdict.RULE_FOUND : Verdict.RELATED;
        return new Answer(verdict, decisions, similar, hits.stream().map(RuleIndex.Hit::document)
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
