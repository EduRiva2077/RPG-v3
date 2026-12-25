package com.tebm.v3.divine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Criaturas do bestiário com poderes e magias, e o Posto Divino, pela API. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:creaturesdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class CreaturesAndGodsTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String campaign;
    private String scene;

    @BeforeEach
    void setUp() throws Exception {
        campaign = "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Deuses\",\"divineRules\":true}").get("id").asText();
        scene = newScene();
    }

    @Test
    void legendaryActionsComeBackOnTheCreaturesTurnAndBreathWaitsForTheDie() throws Exception {
        String dragon = creature("dragao-vermelho-adulto", 5.25, "");
        String hero = creature("cavaleiro", 8.25, "");
        start(dragon, 20, hero, 1);
        assertThat(use(dragon, "lendaria-ataque-com-asas", hero, 5, "\"amount\":7,", 200).toString()).contains("falhou na resistência");
        assertThat(blocked(dragon, "lendaria-ataque-com-asas")).isEqualTo("Ações lendárias: restam 1");
        JsonNode board = use(dragon, "criatura-sopro-flamejante", hero, 5, "\"amount\":10,", 200);
        assertThat(token(board, hero).get("hitPoints").asInt()).isEqualTo(token(board, hero).get("maxHitPoints").asInt() - 25);
        assertThat(blocked(dragon, "criatura-sopro-flamejante")).contains("ainda não recarregou");
        next();
        next();
        assertThat(blocked(dragon, "lendaria-ataque-com-asas")).isNull();
        assertThat(blocked(dragon, "criatura-sopro-flamejante")).contains("ainda não recarregou");
        call(HttpMethod.PUT, scene + "/tokens/" + dragon + "/resources", 200,
                "{\"pool\":\"criatura-sopro-flamejante\",\"used\":0}");
        assertThat(blocked(dragon, "criatura-sopro-flamejante")).isNull();
    }

    @Test
    void theBlowPointsToItsEffectAndOldTokensAdoptTheBook() throws Exception {
        String attacks = ",\"attacks\":[{\"name\":\"Garras\",\"reachM\":1.5,\"attackBonus\":4,\"dice\":\"2d4\",\"damageBonus\":2,\"damageType\":\"cortante\"}]";
        String hero = creature("cavaleiro", 3.75, "");
        String ghoul = last(place("""
                {"x":2.25,"y":5.25,"sheet":{"name":"Carniçal 2","kind":"ENEMY","size":"MEDIUM","icon":"skull","maxHitPoints":22,"armorClass":12,
                 "speedM":9,"abilities":{"strength":13,"dexterity":15,"constitution":10,"intelligence":7,"wisdom":10,"charisma":6}%s}}"""
                .formatted(attacks), 201)).get("id").asText();
        String claw = """
                {"attackerId":"%s","targetId":"%s","attack":0,"cover":"NONE","d20":[15],"damageDice":5}""".formatted(ghoul, hero);
        assertThat(call(HttpMethod.POST, scene + "/attack", 200, claw).get("effect").isNull()).isTrue();
        assertThat(actions(ghoul).at("/book/id").asText()).isEqualTo("carnical");
        call(HttpMethod.PUT, scene + "/tokens/" + ghoul + "/creature", 404, "{\"creature\":\"nada\"}");
        call(HttpMethod.PUT, scene + "/tokens/" + ghoul + "/creature", 200, "{\"creature\":\"carnical\"}");
        assertThat(actions(ghoul).get("book").isNull()).isTrue();
        assertThat(call(HttpMethod.POST, scene + "/attack", 200, claw).get("effect").asText()).isEqualTo("efeito-garras");
        assertThat(token(use(ghoul, "efeito-garras", hero, 1, "", 200), hero).get("conditions").toString()).contains("PARALISADO");
    }

    @Test
    void creaturesCastWithTheirOwnSlotsAndLevel() throws Exception {
        String lich = creature("lich", 5.25, ",\"spells\":[\"bola-de-fogo\",\"raio-de-gelo\"]");
        String target = creature("cavaleiro", 14.25, "");
        JsonNode token = token(call(HttpMethod.GET, scene, 200, ""), lich);
        assertThat(token.at("/slots/2/max").asInt()).isEqualTo(3);
        assertThat(token.get("spellSaveDc").asInt()).isEqualTo(20);
        JsonNode roll = call(HttpMethod.POST, scene + "/attack", 200, """
                {"attackerId":"%s","targetId":"%s","spellId":"raio-de-gelo","cover":"NONE","d20":[19]}""".formatted(lich, target));
        assertThat(roll.at("/roll/dice").asText()).isEqualTo("4d8"); // conjurador de 18º nível
        // Conjuração inata: não há espaços a cobrar
        String djinni = creature("djinni", 20.25, ",\"spells\":[\"onda-trovejante\"]");
        call(HttpMethod.POST, scene + "/spell", 200, """
                {"casterId":"%s","spellId":"onda-trovejante","slotLevel":1,"spendSlot":true,"x":20.25,"y":5}""".formatted(djinni));
    }

    @Test
    void divineRankIsOptInAndNeedsRequirements() throws Exception {
        call(HttpMethod.PUT, campaign, 200, "{\"name\":\"Deuses\",\"divineRules\":false}");
        assertThat(place(god(5, ""), 409).get("detail").asText()).contains("Ligue Deuses e Divindades");
        assertThat(call(HttpMethod.POST, campaign + "/oracle", 200, "{\"question\":\"Aura Divina posto divino\"}").toString())
                .doesNotContain("\"Deuses e Divindades\"");
        call(HttpMethod.PUT, campaign, 200, "{\"name\":\"Deuses\",\"divineRules\":true}");
        assertThat(call(HttpMethod.POST, campaign + "/oracle", 200, "{\"question\":\"Aura Divina posto divino\"}").toString())
                .contains("\"Deuses e Divindades\"");
        assertThat(place(god(5, "\"ataque-aniquilador\""), 409).get("detail").asText()).contains("exige Posto Divino 10");
        assertThat(place(god(0, "\"poderio-divino\",\"necro-aura\""), 409).get("detail").asText()).contains("tem 1 talento divino");
        // Renomear sem falar da regra não a desliga
        assertThat(call(HttpMethod.PUT, campaign, 200, "{\"name\":\"Outro nome\"}").get("divineRules").asBoolean()).isTrue();
    }

    @Test
    void divineRankChangesTheNumbersOfACreature() throws Exception {
        JsonNode god = last(place(god(8, "\"sentidos-de-batalha\""), 201));
        assertThat(god.at("/divinity/title").asText()).isEqualTo("Divindade menor");
        assertThat(god.get("maxHitPoints").asInt()).isEqualTo(100 + 4 * 8); // CON 18
        assertThat(god.get("baseMaxHitPoints").asInt()).isEqualTo(100);
        assertThat(god.get("proficiencyBonus").asInt()).isEqualTo(2 + 3);
        assertThat(god.at("/abilities/0/score").asInt()).isEqualTo(17);
        assertThat(god.at("/abilities/0/base").asInt()).isEqualTo(10);
        assertThat(god.get("currentArmorClass").asInt()).isEqualTo(10 + 4 + 5 + 5); // CAR 20
        assertThat(god.get("speedM").asDouble()).isEqualTo(18);
        assertThat(god.at("/abilities/0/save").asInt()).isEqualTo(3 + 4);
        String id = god.get("id").asText();
        String hero = creature("cavaleiro", 14.25, "");
        assertThat(token(damage(id, 20, "fogo", true), id).get("hitPoints").asInt()).isEqualTo(122);
        assertThat(token(damage(id, 20, "cortante", false), id).get("hitPoints").asInt()).isEqualTo(122);
        assertThat(token(damage(id, 20, "cortante", true), id).get("hitPoints").asInt()).isEqualTo(112);
        assertThat(token(damage(id, 20, "veneno", true), id).get("hitPoints").asInt()).isEqualTo(112);
        call(HttpMethod.PUT, scene + "/tokens/" + id + "/conditions", 409, "{\"conditions\":[\"AMEDRONTADO\"]}");
        start(hero, 20, id, 1);
        JsonNode board = next();
        assertThat(token(board, id).get("hitPoints").asInt()).isEqualTo(125); // 8 + CAR 5
        assertThat(board.at("/chronicle/0/message").asText()).contains("regenerou 13 PV");
    }

    @Test
    void auraSparesEqualGodsAndDivineActionsAreCounted() throws Exception {
        String god = last(place(god(10, "\"poderio-divino\""), 201)).get("id").asText();
        String peer = last(place(god(10, ""), 201)).get("id").asText();
        String hero = creature("cavaleiro", 14.25, "");
        assertThat(use(god, "divino-aura-cegar", peer, 1, "", 409).get("detail").asText()).contains("Posto Divino igual ou maior");
        JsonNode board = use(god, "divino-aura-cegar", hero, 1, "", 200);
        assertThat(token(board, hero).get("conditions").toString()).contains("CEGO");
        use(god, "divino-acao-magia", null, 0, "", 200);
        assertThat(blocked(god, "divino-aura-cegar")).contains("até o próximo turno");
        JsonNode pool = power(god, "divino-acao-magia");
        assertThat(pool.get("used").asInt()).isEqualTo(3);
        assertThat(pool.at("/power/pool/max").asInt()).isEqualTo(9);
        JsonNode parts = call(HttpMethod.POST, scene + "/attack", 200, """
                {"attackerId":"%s","targetId":"%s","attack":0,"cover":"NONE","forceMode":"NORMAL","d20":[19]}""".formatted(god, hero)).at("/roll/parts");
        assertThat(parts.toString()).contains("Poderio Divino").contains("2d8");
    }

    @Test
    void greaterGodsNeverRollLowNorRollDamage() throws Exception {
        String god = last(place(god(16, "\"ataque-aniquilador\",\"poderio-divino\"").replace("\"strength\":10", "\"strength\":24"), 201))
                .get("id").asText();
        String hero = creature("cavaleiro", 6.75, "");
        JsonNode done = call(HttpMethod.POST, scene + "/attack", 200, """
                {"attackerId":"%s","targetId":"%s","attack":0,"cover":"NONE","forceMode":"NORMAL","d20":[1]}""".formatted(god, hero));
        assertThat(done.at("/roll/d20").asInt()).isEqualTo(10);
        assertThat(done.at("/roll/hit").asBoolean()).isTrue();
        assertThat(done.get("damage").asInt()).isEqualTo(8 + 3 + 30); // 1d8+3 e 3d10, tudo no máximo
        JsonNode board = use(god, "divino-aniquilador", hero, 1, "", 200);
        assertThat(token(board, hero).get("hitPoints").asInt()).isZero();
    }

    @Test
    void characterAscendsAndEarnsAnActionOutsideTheTurn() throws Exception {
        String low = character(3, "\"strength\":10,\"dexterity\":20,\"constitution\":18,\"intelligence\":17,\"wisdom\":17,\"charisma\":20");
        assertThat(call(HttpMethod.POST, campaign + "/characters", 409, low).get("detail").asText()).contains("pelo menos 17").contains("FOR");
        String sheet = character(3, "\"strength\":20,\"dexterity\":20,\"constitution\":18,\"intelligence\":17,\"wisdom\":17,\"charisma\":20");
        JsonNode check = call(HttpMethod.POST, campaign + "/characters/check", 200, sheet);
        assertThat(check.get("violations")).isEmpty();
        assertThat(check.get("suggestedHitPoints").asInt()).isEqualTo(5 * 10 + 5 * (4 + 2) + 4 * 3);
        assertThat(check.at("/derived/proficiencyBonus").asInt()).isEqualTo(3 + 2);
        assertThat(check.at("/derived/armorClass").asInt()).isEqualTo(10 + 1 + 5 + 5);
        assertThat(check.at("/derived/speedM").asDouble()).isEqualTo(15);
        String id = call(HttpMethod.POST, campaign + "/characters", 201, sheet).get("id").asText();
        String hero = last(call(HttpMethod.POST, scene + "/characters", 201,
                "{\"characterId\":\"%s\",\"x\":0.75,\"y\":5.25}".formatted(id))).get("id").asText();
        JsonNode token = token(call(HttpMethod.GET, scene, 200, ""), hero);
        assertThat(token.get("currentArmorClass").asInt()).isEqualTo(21);
        assertThat(token.get("speedM").asDouble()).isEqualTo(15);
        assertThat(token.get("hitPoints").asInt()).isEqualTo(92);
        assertThat(token.get("maxHitPoints").asInt()).isEqualTo(92);
        String foe = creature("cavaleiro", 2.25, "");
        start(foe, 20, hero, 1);
        assertThat(actions(hero).at("/powers").toString()).contains("divino-acao-ataque");
        // Fora do turno: a ação divina paga um ataque e não gasta a reação
        use(hero, "divino-acao-ataque", null, 0, "", 200);
        call(HttpMethod.POST, scene + "/attack", 200, """
                {"attackerId":"%s","targetId":"%s","attack":0,"cover":"NONE","d20":[15]}""".formatted(hero, foe));
        assertThat(actions(hero).at("/turn/reactionUsed").asBoolean()).isFalse();
    }

    private String god(int rank, String talents) {
        return """
                {"x":3.75,"y":0.75,"sheet":{"name":"Deus","kind":"ENEMY","size":"MEDIUM","icon":"moon","maxHitPoints":100,"armorClass":13,
                 "speedM":9,"abilities":{"strength":10,"dexterity":10,"constitution":18,"intelligence":10,"wisdom":10,"charisma":20},
                 "attacks":[{"name":"Lâmina","reachM":60,"attackBonus":20,"dice":"1d8","damageBonus":3,"damageType":"cortante"}],
                 "divine":{"rank":%d,"talents":[%s]}}}""".formatted(rank, talents);
    }

    private static String character(int rank, String abilities) {
        return """
                {"level":5,"experience":0,"sheet":{"name":"Auriel","characterClass":"GUERREIRO","race":"HUMANO","icon":"sword",
                 "maxHitPoints":92,"speedM":9,"abilities":{%s},"divine":{"rank":%d}}}""".formatted(abilities, rank);
    }

    private JsonNode place(String body, int status) throws Exception {
        return call(HttpMethod.POST, scene + "/tokens", status, body);
    }

    /** Uma criatura do bestiário com 10 em tudo: os poderes e a conjuração vêm do id. */
    private String creature(String id, double x, String more) throws Exception {
        return last(place("""
                {"x":%s,"y":5.25,"creature":"%s","sheet":{"name":"%s","kind":"ENEMY","size":"MEDIUM","icon":"axe","maxHitPoints":60,
                 "armorClass":13,"speedM":9,"level":0,"proficiencyBonus":7,"abilities":{"strength":10,"dexterity":10,"constitution":10,
                 "intelligence":20,"wisdom":10,"charisma":10}%s}}""".formatted(x, id, id, more), 201)).get("id").asText();
    }

    private static JsonNode last(JsonNode board) {
        return board.get("tokens").get(board.get("tokens").size() - 1);
    }

    private JsonNode use(String token, String power, String target, int d20, String more, int status) throws Exception {
        String aim = target == null ? "" : "\"targetIds\":[\"%s\"],\"saves\":{\"%s\":%d},".formatted(target, target, d20);
        return call(HttpMethod.POST, scene + "/tokens/" + token + "/powers", status, "{" + aim + more + "\"powerId\":\"" + power + "\"}");
    }

    private JsonNode power(String token, String id) throws Exception {
        for (JsonNode p : actions(token).get("powers")) {
            if (p.at("/power/id").asText().equals(id)) {
                return p;
            }
        }
        throw new AssertionError(id + " não está em " + actions(token).get("powers"));
    }

    private String blocked(String token, String power) throws Exception {
        return power(token, power).get("blocked").textValue();
    }

    private JsonNode damage(String token, int amount, String type, boolean magical) throws Exception {
        return call(HttpMethod.POST, scene + "/tokens/" + token + "/hit-points", 200,
                "{\"delta\":-%d,\"damageType\":\"%s\",\"magical\":%s}".formatted(amount, type, magical));
    }

    private JsonNode next() throws Exception {
        return call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
    }

    private void start(String a, int ia, String b, int ib) throws Exception {
        call(HttpMethod.POST, scene + "/combat/start", 200, "{\"initiatives\":{\"%s\":%d,\"%s\":%d}}".formatted(a, ia, b, ib));
    }

    private JsonNode actions(String token) throws Exception {
        return call(HttpMethod.GET, scene + "/tokens/" + token + "/actions", 200, "");
    }

    private static JsonNode token(JsonNode board, String id) {
        for (JsonNode t : board.get("tokens")) {
            if (t.get("id").asText().equals(id)) {
                return t;
            }
        }
        throw new AssertionError("token ausente: " + id);
    }

    private String newScene() throws Exception {
        return "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Cripta\",\"terrain\":\"STONE\",\"widthM\":30,\"heightM\":21,\"gridEnabled\":true}").get("id").asText();
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = mvc.perform(request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }
}
