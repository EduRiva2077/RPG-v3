package com.tebm.v3.divine;

import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.compendium.Compendium;
import com.tebm.v3.token.AbilityScores;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Confere o Posto Divino de uma ficha ou criatura antes de salvar. */
@Component
public class DivineRules {

    private final CampaignService campaigns;
    private final Compendium compendium;

    DivineRules(CampaignService campaigns, Compendium compendium) {
        this.campaigns = campaigns;
        this.compendium = compendium;
    }

    /**
     * @param current    o que já estava salvo: desligar a regra não estraga quem já é divino
     * @param classLevel nível do personagem na classe pedida pelo talento; null para criaturas
     */
    public List<String> violations(UUID campaignId, DivineSheet next, DivineSheet current, AbilityScores scores,
                                   Function<DivineTalent, Integer> classLevel) {
        if (next == null || next.equals(current)) {
            return List.of();
        }
        if (!campaigns.get(campaignId).divineRules()) {
            return List.of("Ligue Deuses e Divindades na campanha para usar Posto Divino");
        }
        Divinity d = Divinity.of(next);
        List<String> found = new ArrayList<>();
        if (next.talents().size() > d.talentLimit()) {
            found.add("Posto Divino " + d.rank() + " tem " + d.talentLimit() + (d.talentLimit() == 1 ? " talento divino" : " talentos divinos"));
        }
        for (String id : next.talents()) {
            DivineTalent talent = compendium.findDivineTalent(id);
            String refusal = talent == null ? null : talent.refusal(next.rank(), scores, classLevel.apply(talent));
            if (refusal != null) {
                found.add(refusal);
            }
        }
        return found;
    }
}
