package com.tebm.v3.oracle;

import com.tebm.v3.NeedsBooks;
import com.tebm.v3.TableTest;
import com.tebm.v3.campaign.CampaignService;
import com.tebm.v3.campaign.CampaignDtos.CampaignRequest;
import com.tebm.v3.oracle.OracleService.Answer;
import com.tebm.v3.oracle.OracleService.Verdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Perguntas como o Mestre as faz, com o trecho que as responde. */
@TableTest
@TestPropertySource(properties = "tebm.rules-dir=${TEST_RULES_DIR:../livros}")
class OracleTests {

    @Autowired
    private OracleService oracle;
    @Autowired
    private CampaignService campaigns;

    private UUID campaign;

    @BeforeEach
    void setUp() {
        campaign = newCampaign();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Como funciona agarrar?                              | Agarrado                    | 289
            O que é CA?                                         | Classe de Armadura          | 178
            Quantos PV recupero no descanso curto?              | Descanso Curto              | 187
            Quanto de bônus na CA dá a meia-cobertura?          | Cobertura                   | 196
            Terreno difícil                                     | Terreno Difícil             | 190
            Ataque de oportunidade                              | Ataques de Oportunidade     | 195
            ataque com duas armas                               | Combater com Duas Armas     | 195
            Como funciona a concentração?                       | Concentração                | 203
            magia como ação bônus                               | Ação Bônus                  | 202
            Atacar alguém invisível                             | Invisível                   | 291
            condição envenenado                                 | Envenenado                  | 290
            Quanto custa levantar depois de caído?              | Estar Caído                 | 190
            bola de fogo                                        | Bola de Fogo                | 221
            dano de queda                                       | Queda                       | 184
            quantos itens posso sintonizar?                     | Sintonização                | 137
            lutar montado em um cavalo                          | Combate Montado             | 198
            """)
    @NeedsBooks
    void quotesTheRightPage(String question, String title, int page) {
        var best = oracle.ask(campaign, question).passages().getFirst();
        assertThat(best.title()).isEqualTo(title);
        assertThat(best.page()).isEqualTo(page);
        assertThat(best.source()).isNotBlank();
    }

    @Test
    @NeedsBooks
    void saysWhenTheBooksDoNotAnswer() {
        assertThat(oracle.ask(campaign, "Posso hackear o computador do dragão?").verdict()).isEqualTo(Verdict.NOT_FOUND);
        assertThat(oracle.ask(campaign, "Quanto custa uma pizza na taverna?").verdict()).isEqualTo(Verdict.NOT_FOUND);
        assertThat(oracle.ask(campaign, "como que se por").verdict()).isEqualTo(Verdict.NOT_FOUND);
        // Há trechos próximos, mas nenhum responde: nunca como regra encontrada
        assertThat(oracle.ask(campaign, "nocautear em vez de matar").verdict()).isEqualTo(Verdict.RELATED);
    }

    /** Citar o trecho errado como regra é pior do que dizer que só achou algo parecido. */
    @Test
    @NeedsBooks
    void answersTheQuestionsOfARealTable() throws IOException {
        List<String> missed = new ArrayList<>();
        List<String> wrong = new ArrayList<>();
        List<String> questions = Files.readAllLines(Path.of("src/test/resources/perguntas-oraculo.txt")).stream()
                .filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        for (String line : questions) {
            String[] parts = line.split("\\|");
            Answer a = oracle.ask(campaign, parts[0]);
            String first = a.passages().isEmpty() ? "" : a.passages().getFirst().title();
            boolean right = parts[1].equals("-") ? a.verdict() != Verdict.RULE_FOUND : List.of(parts[1].split(";")).stream().anyMatch(first::equalsIgnoreCase);
            if (!right) {
                (a.verdict() == Verdict.RULE_FOUND ? wrong : missed).add(parts[0] + " → " + first);
            }
        }
        assertThat(questions).hasSizeGreaterThan(140);
        // Falha conhecida: cita o Guia do Mestre, sobre armas de fogo, antes do bônus de proficiência do Livro do Jogador.
        assertThat(wrong).allMatch(w -> w.startsWith("O que é proficiência?"));
        assertThat(missed.size()).as(missed.toString()).isLessThanOrEqualTo(questions.size() / 20);
    }

    @Test
    void aRulingAnswersOnlyItsOwnSubject() {
        oracle.register(campaign, "Beber poção", "Beber uma poção custa uma ação bônus nesta campanha.");
        oracle.register(campaign, "Espada longa arremessada", "Alcance de 6 m, usa Força e causa 1d6.");
        assertThat(decided("Quanto custa beber uma poção?")).isEqualTo("Beber poção");
        assertThat(decided("Posso arremessar minha espada longa?")).isEqualTo("Espada longa arremessada");
        for (String other : new String[] {"Magia como ação bônus", "Qual o dano da espada longa?", "Alcance de magia usa Força?"}) {
            Answer a = oracle.ask(campaign, other);
            assertThat(a.verdict()).as(other).isNotEqualTo(Verdict.CAMPAIGN_RULE);
            assertThat(a.rulings()).as(other).isEmpty();
        }
        // Parecida, aparece à parte
        assertThat(oracle.ask(campaign, "Qual o dano da espada longa?").similar()).extracting("title").containsExactly("Espada longa arremessada");
    }

    @Test
    void rulingsNeverCrossCampaigns() {
        oracle.register(campaign, "Beber poção", "Custa uma ação bônus.");
        Answer other = oracle.ask(newCampaign(), "Quanto custa beber uma poção?");
        assertThat(other.rulings()).isEmpty();
        assertThat(other.similar()).isEmpty();
    }

    private String decided(String question) {
        Answer a = oracle.ask(campaign, question);
        assertThat(a.verdict()).as(question).isEqualTo(Verdict.CAMPAIGN_RULE);
        return a.rulings().getFirst().title();
    }

    private UUID newCampaign() {
        return campaigns.create(new CampaignRequest("Oráculo", null)).id();
    }
}
