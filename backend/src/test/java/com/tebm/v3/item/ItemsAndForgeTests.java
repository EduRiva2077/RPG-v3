package com.tebm.v3.item;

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

/** Itens, mochila e conteúdo próprio (raça, classe, subclasse, antecedente) pela API. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:itemsdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class ItemsAndForgeTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String campaign;
    private String scene;

    @BeforeEach
    void setUp() throws Exception {
        campaign = "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Itens\"}").get("id").asText();
        scene = "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Cripta\",\"terrain\":\"STONE\",\"widthM\":30,\"heightM\":21,\"gridEnabled\":true}").get("id").asText();
    }

    @Test
    void wornItemsChangeTheSheetAndTheToken() throws Exception {
        String hero = create("Bram", "\"characterClass\":\"GUERREIRO\"", 5, "");
        String token = place(hero, 0.75, 0.75);
        assertThat(token(board(), token).get("armorClass").asInt()).isEqualTo(13); // 10 + DES 3

        add(hero, "item-cota-de-malha", 1);
        JsonNode c = wear(hero, "item-cota-de-malha", true, false, 200);
        assertThat(c.at("/derived/armorClass").asInt()).isEqualTo(16);
        add(hero, "item-escudo-mais-1", 1);
        assertThat(wear(hero, "item-escudo-mais-1", true, false, 200).at("/derived/armorClass").asInt()).isEqualTo(19);
        assertThat(token(board(), token).get("armorClass").asInt()).isEqualTo(19);
        // CHA 10 sem FOR 13: 3 m a menos
        assertThat(c.at("/derived/speedM").asDouble()).isEqualTo(6);

        add(hero, "item-placas", 1);
        assertThat(wear(hero, "item-placas", true, false, 409).get("detail").asText()).contains("Tire antes: Cota de malha");

        // Anel de proteção só vale sintonizado
        add(hero, "item-anel-de-protecao", 1);
        assertThat(wear(hero, "item-anel-de-protecao", true, false, 200).at("/derived/armorClass").asInt()).isEqualTo(19);
        c = wear(hero, "item-anel-de-protecao", true, true, 200);
        assertThat(c.at("/derived/armorClass").asInt()).isEqualTo(20);
        assertThat(save(c, "SAB")).isEqualTo(3); // +2 e +1 do anel
        assertThat(save(c, "CON")).isEqualTo(5); // +1, proficiência 3 e o anel
        assertThat(ability(token(board(), token), "CON").get("save").asInt()).isEqualTo(5);

        // Amuleto de saúde: CON 12 vira 19, +3 PV por nível
        add(hero, "item-amuleto-de-saude", 1);
        c = wear(hero, "item-amuleto-de-saude", true, true, 200);
        assertThat(c.at("/derived/maxHitPoints").asInt()).isEqualTo(45);
        assertThat(c.at("/sheet/maxHitPoints").asInt()).isEqualTo(30);
        c = wear(hero, "item-amuleto-de-saude", false, true, 200);
        assertThat(c.at("/derived/maxHitPoints").asInt()).isEqualTo(30);
    }

    @Test
    void proficiencyAttunementAndWeightHaveLimits() throws Exception {
        String mage = create("Ada", "\"characterClass\":\"MAGO\"", 3, "");
        add(mage, "item-couro", 1);
        assertThat(wear(mage, "item-couro", true, false, 409).get("detail").asText()).contains("não tem proficiência");
        add(mage, "item-que-nao-existe", 1, 404);

        for (String id : new String[] {"item-anel-de-protecao", "item-manto-de-protecao", "item-amuleto-de-saude", "item-pedra-da-boa-sorte"}) {
            add(mage, id, 1);
        }
        wear(mage, "item-anel-de-protecao", true, true, 200);
        wear(mage, "item-manto-de-protecao", true, true, 200);
        wear(mage, "item-amuleto-de-saude", true, true, 200);
        assertThat(wear(mage, "item-pedra-da-boa-sorte", true, true, 409).get("detail").asText()).contains("Já são 3");

        // FOR 10 carrega 75 kg; 30 pés de cabra pesam 75 kg e o couro passa do limite
        JsonNode c = add(mage, "item-pe-de-cabra", 30);
        assertThat(c.at("/derived/pack/overloaded").asBoolean()).isTrue();
        assertThat(c.at("/derived/speedM").asDouble()).isEqualTo(1.5);

        String other = create("Bia", "\"characterClass\":\"LADINO\"", 3, "");
        call(HttpMethod.POST, "/api/v1/characters/" + mage + "/inventory/" + key(mage, "item-pe-de-cabra") + "/give", 200,
                "{\"characterId\":\"" + other + "\",\"quantity\":29}");
        assertThat(character(mage).at("/derived/speedM").asDouble()).isEqualTo(9);
        assertThat(character(other).at("/sheet/inventory/0/quantity").asInt()).isEqualTo(29);
        assertThat(call(HttpMethod.PUT, "/api/v1/characters/" + mage + "/coins", 200,
                "{\"copper\":0,\"silver\":0,\"electrum\":0,\"gold\":50,\"platinum\":0}").at("/sheet/coins/gold").asInt()).isEqualTo(50);
    }

    @Test
    void potionCostsTheActionHealsAndComesBackWithUndo() throws Exception {
        String hero = create("Bram", "\"characterClass\":\"GUERREIRO\"", 1, "");
        String token = place(hero, 0.75, 0.75);
        String foe = place(create("Rui", "\"characterClass\":\"LADINO\"", 1, ""), 2.25, 0.75);
        call(HttpMethod.POST, scene + "/tokens/" + token + "/hit-points", 200, "{\"delta\":-20,\"magical\":false}");
        add(hero, "item-pocao-de-cura", 2);
        call(HttpMethod.POST, scene + "/combat/start", 200, "{\"initiatives\":{\"%s\":20,\"%s\":1}}".formatted(token, foe));
        String use = scene + "/tokens/" + token + "/items";
        String key = key(hero, "item-pocao-de-cura");
        assertThat(call(HttpMethod.POST, use, 409, "{\"key\":\"" + key + "\"}").get("detail").asText()).contains("2d4");
        JsonNode board = call(HttpMethod.POST, use, 200, "{\"key\":\"" + key + "\",\"amount\":5}");
        assertThat(token(board, token).get("hitPoints").asInt()).isEqualTo(17);
        assertThat(character(hero).at("/sheet/inventory/0/quantity").asInt()).isEqualTo(1);
        JsonNode options = call(HttpMethod.GET, scene + "/tokens/" + token + "/actions", 200, "");
        assertThat(options.at("/items/0/blocked").asText()).contains("já foi usada");
        assertThat(options.at("/refusals/DASH").asText()).contains("já foi usada");
        assertThat(options.at("/refusals/STAND_UP").asText()).contains("não está caído");
        assertThat(options.at("/refusals/EXTRA_ACTION").isMissingNode()).isTrue();
        assertThat(call(HttpMethod.POST, scene + "/tokens/" + token + "/turn-action", 409, "{\"action\":\"DASH\"}").get("detail").asText())
                .isEqualTo(options.at("/refusals/DASH").asText() + ".");

        call(HttpMethod.POST, scene + "/undo", 200, "");
        assertThat(token(board(), token).get("hitPoints").asInt()).isEqualTo(10);
        assertThat(character(hero).at("/sheet/inventory/0/quantity").asInt()).isEqualTo(2);
    }

    @Test
    void forgedItemFollowsTheBookAndUpdatesWhoCarriesIt() throws Exception {
        assertThat(forge("items", item("Elmo", "\"type\":\"MARAVILHOSO\",\"armorClassBonus\":9"), 400)).isNotNull();
        assertThat(forge("items", item("Chapa", "\"type\":\"ARMADURA\",\"armor\":{\"type\":\"ARMADURA_LEVE\",\"base\":18,\"minStrength\":0}"), 409)
                .get("detail").asText()).contains("no máximo 12");
        String helm = forge("items", item("Elmo", "\"type\":\"MARAVILHOSO\",\"armorClassBonus\":1"), 201).get("id").asText();
        String hero = create("Bram", "\"characterClass\":\"GUERREIRO\"", 1, "");
        String token = place(hero, 0.75, 0.75);
        add(hero, helm, 1);
        wear(hero, helm, true, false, 200);
        assertThat(token(board(), token).get("armorClass").asInt()).isEqualTo(14);
        call(HttpMethod.PUT, campaign + "/homebrew/items/" + helm, 200, item("Elmo", "\"type\":\"MARAVILHOSO\",\"armorClassBonus\":3"));
        assertThat(token(board(), token).get("armorClass").asInt()).isEqualTo(16);
        call(HttpMethod.DELETE, campaign + "/homebrew/" + helm, 204, "");
        assertThat(character(hero).at("/derived/armorClass").asInt()).isEqualTo(16);
    }

    @Test
    void ownRaceClassAndSubclassPlayByTheSameRules() throws Exception {
        assertThat(forge("races", race("{\"FOR\":2,\"CON\":2,\"DES\":1}"), 409).get("detail").asText()).contains("no máximo 4");
        String race = forge("races", race("{\"DES\":2,\"SAB\":1}"), 201).get("id").asText();

        assertThat(forge("classes", type("Vidente", 12, "FULL", "[\"SAB\",\"INT\"]", "[]"), 409).get("detail").asText()).contains("d8");
        assertThat(forge("classes", type("Vidente", 8, "FULL", "[\"DES\",\"SAB\"]", "[]"), 409).get("detail").asText()).contains("resistência");
        assertThat(forge("classes", type("Mago", 8, "FULL", "[\"SAB\",\"INT\"]", "[]"), 409).get("detail").asText()).contains("no livro");
        String power = forge("powers", """
                {"name":"Presságio","economy":"FREE","uses":1,"recovery":"LONG","targets":"SELF","amount":"NONE","bonus":0,"halfOnSave":false,
                 "extraAction":false,"classes":[],"minLevel":1}""", 201).get("id").asText();
        String seer = forge("classes", type("Vidente", 8, "FULL", "[\"SAB\",\"INT\"]",
                "[{\"level\":1,\"title\":\"Olho interior\",\"text\":\"Vê além.\",\"powerId\":\"" + power + "\"},{\"level\":9,\"title\":\"Tarde\"}]"), 201)
                .get("id").asText();
        String path = forge("subclasses", "{\"name\":\"Olho da Lua\",\"ofClass\":\"Vidente\",\"proficiencies\":[\"ARMADURA_MEDIA\"],"
                + "\"features\":[{\"level\":2,\"title\":\"Maré\"}]}", 201).get("id").asText();

        String own = "\"race\":\"OUTRA\",\"raceId\":\"" + race + "\",\"characterClass\":\"PROPRIA\",\"classId\":\"" + seer + "\"";
        assertThat(call(HttpMethod.POST, campaign + "/characters", 409, sheet("X", "\"characterClass\":\"PROPRIA\"", 1, "")).get("detail").asText())
                .contains("qual classe criada");
        // Bola de fogo é de 3º nível: um Vidente de 3º chega ao 2º, como um mago
        assertThat(call(HttpMethod.POST, campaign + "/characters", 409, sheet("X", own, 3, "\"spells\":[\"bola-de-fogo\"]")).get("detail").asText())
                .contains("Vidente de nível 3 chega ao 2º");
        String hero = create("Iara", own, 5, "\"subclass\":\"Olho da Lua\",\"spells\":[\"bola-de-fogo\"],\"weapons\":[\"adaga\"]");
        JsonNode c = character(hero);
        assertThat(c.at("/derived/hitDice").asText()).isEqualTo("5d8");
        assertThat(c.at("/derived/slots").size()).isEqualTo(3);
        assertThat(c.at("/derived/preparedLimit").asInt()).isEqualTo(7); // nível 5 e SAB +2
        assertThat(save(c, "SAB")).isEqualTo(5);
        assertThat(c.at("/derived/powers").toString()).contains("Presságio");
        assertThat(call(HttpMethod.GET, "/api/v1/characters/" + hero + "/features", 200, "").toString())
                .contains("Olho interior").contains("Maré").contains("Visão antiga").doesNotContain("Tarde");
        add(hero, "item-camisao-de-malha", 1); // a subclasse dá armadura média
        wear(hero, "item-camisao-de-malha", true, false, 200);
        String token = place(hero, 0.75, 0.75);
        assertThat(token(board(), token).get("subtitle").asText()).isEqualTo("Povo da Maré, Vidente 5");
        assertThat(ability(token(board(), token), "SAB").get("save").asInt()).isEqualTo(5);

        // Renomear na forja acompanha a ficha, a subclasse e a miniatura
        call(HttpMethod.PUT, campaign + "/homebrew/classes/" + seer, 200, type("Oráculo", 8, "FULL", "[\"SAB\",\"INT\"]", "[]"));
        call(HttpMethod.PUT, campaign + "/homebrew/subclasses/" + path, 200,
                "{\"name\":\"Olho do Sol\",\"ofClass\":\"Oráculo\",\"proficiencies\":[\"ARMADURA_MEDIA\"],\"features\":[]}");
        assertThat(token(board(), token).get("subtitle").asText()).contains("Oráculo 5");
        c = character(hero);
        assertThat(c.at("/sheet/subclass").asText()).isEqualTo("Olho do Sol");
        assertThat(c.at("/derived/armorClass").asInt()).isEqualTo(15);

        call(HttpMethod.POST, "/api/v1/characters/" + hero + "/experience", 200, "{\"amount\":20000}");
        JsonNode next = call(HttpMethod.GET, "/api/v1/characters/" + hero + "/level-up", 200, "");
        assertThat(next.get("hitDie").asInt()).isEqualTo(8);
        assertThat(call(HttpMethod.POST, "/api/v1/characters/" + hero + "/level-up", 200, "{\"hitDie\":8}").get("level").asInt()).isEqualTo(6);
    }

    @Test
    void ownBackgroundHasTwoSkills() throws Exception {
        assertThat(forge("backgrounds", "{\"name\":\"Coveiro\",\"skills\":[\"RELIGIAO\"]}", 400)).isNotNull();
        forge("backgrounds", "{\"name\":\"Coveiro\",\"skills\":[\"RELIGIAO\",\"MEDICINA\"],\"feature\":\"Silêncio\"}", 201);
        assertThat(forge("backgrounds", "{\"name\":\"coveiro\",\"skills\":[\"RELIGIAO\",\"MEDICINA\"]}", 409).get("detail").asText())
                .contains("já tem");
        assertThat(call(HttpMethod.GET, campaign + "/homebrew", 200, "").at("/backgrounds/0/feature").asText()).isEqualTo("Silêncio");
    }

    private static String item(String name, String extra) {
        return "{\"name\":\"" + name + "\",\"attunement\":false,\"weightKg\":1,\"page\":0," + extra + "}";
    }

    private static String race(String increases) {
        return "{\"name\":\"Povo da Maré\",\"size\":\"MEDIUM\",\"speedM\":9,\"increases\":" + increases
                + ",\"hitPointsPerLevel\":0,\"features\":[{\"level\":1,\"title\":\"Visão antiga\"}]}";
    }

    private static String type(String name, int die, String casting, String saves, String features) {
        return """
                {"name":"%s","hitDie":%d,"saves":%s,"primary":["SAB"],"casting":"%s","spellAbility":"SAB","spellList":"Mago","prepares":true,
                 "proficiencies":["ARMAS_SIMPLES"],"skillChoices":2,"extraAttacks":[],"features":%s}""".formatted(name, die, saves, casting, features);
    }

    private JsonNode forge(String kind, String body, int status) throws Exception {
        return call(HttpMethod.POST, campaign + "/homebrew/" + kind, status, body);
    }

    private JsonNode add(String character, String item, int quantity) throws Exception {
        return add(character, item, quantity, 200);
    }

    private JsonNode add(String character, String item, int quantity, int status) throws Exception {
        return call(HttpMethod.POST, "/api/v1/characters/" + character + "/inventory", status,
                "{\"itemId\":\"" + item + "\",\"quantity\":" + quantity + "}");
    }

    private String key(String character, String item) throws Exception {
        for (JsonNode e : character(character).at("/sheet/inventory")) {
            if (e.at("/item/id").asText().equals(item)) {
                return e.get("key").asText();
            }
        }
        throw new AssertionError("item ausente: " + item);
    }

    private JsonNode wear(String character, String item, boolean equipped, boolean attuned, int status) throws Exception {
        return call(HttpMethod.PUT, "/api/v1/characters/" + character + "/inventory/" + key(character, item), status,
                "{\"quantity\":1,\"equipped\":" + equipped + ",\"attuned\":" + attuned + "}");
    }

    private static int save(JsonNode character, String code) {
        return ability(character.get("derived"), code).get("save").asInt();
    }

    private static JsonNode ability(JsonNode of, String code) {
        for (JsonNode a : of.get("abilities")) {
            if (a.get("code").asText().equals(code)) {
                return a;
            }
        }
        throw new AssertionError(code);
    }

    private String create(String name, String who, int level, String extra) throws Exception {
        return call(HttpMethod.POST, campaign + "/characters", 201, sheet(name, who, level, extra)).get("id").asText();
    }

    private static String sheet(String name, String who, int level, String extra) {
        return """
                {"level":%d,"experience":0,"sheet":{"name":"%s",%s,"icon":"sword","maxHitPoints":30,"speedM":9,
                 "abilities":{"strength":10,"dexterity":16,"constitution":12,"intelligence":16,"wisdom":14,"charisma":10}%s}}"""
                .formatted(level, name, who, extra.isEmpty() ? "" : "," + extra);
    }

    private JsonNode character(String id) throws Exception {
        return call(HttpMethod.GET, "/api/v1/characters/" + id, 200, "");
    }

    private String place(String id, double x, double y) throws Exception {
        JsonNode tokens = call(HttpMethod.POST, scene + "/characters", 201,
                "{\"characterId\":\"" + id + "\",\"x\":" + x + ",\"y\":" + y + "}").get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
    }

    private JsonNode board() throws Exception {
        return call(HttpMethod.GET, scene, 200, "");
    }

    private static JsonNode token(JsonNode board, String id) {
        for (JsonNode t : board.get("tokens")) {
            if (t.get("id").asText().equals(id)) {
                return t;
            }
        }
        throw new AssertionError("token ausente: " + id);
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = mvc.perform(request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }
}
