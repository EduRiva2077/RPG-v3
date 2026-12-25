package com.tebm.v3.character;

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

/** Ficha persistente, regras de classe, XP e forja pela API. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:characterdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class CharacterFlowTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String campaign;
    private String scene;

    @BeforeEach
    void setUp() throws Exception {
        campaign = "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Fichas\"}").get("id").asText();
        scene = newScene();
    }

    @Test
    void monkStrikesTwiceThenEarnsTheMartialArtsStrike() throws Exception {
        String monk = create("Kael", "MONGE", 5, "\"weapons\":[\"bordao\"]");
        String orc = enemy("Orc", 2.25, 0, 50);
        String token = place(monk, 0.75, 0.75);
        start(token, 20, orc, 1);

        // DES 16 (+3) no lugar de FOR 10, proficiência +3
        assertThat(option(token, "Bordão").at("/attack/attackBonus").asInt()).isEqualTo(6);
        assertThat(blocked(token, "Golpe extra (Artes Marciais)")).contains("Depois de atacar");
        hit(token, orc, "Bordão", 200);
        assertThat(actions(token).at("/turn/attacksLeft").asInt()).isEqualTo(1);
        hit(token, orc, "Ataque desarmado", 200);
        assertThat(blocked(token, "Bordão")).isEqualTo("Os 2 ataques deste turno já foram feitos");
        assertThat(hit(token, orc, "Bordão", 409).get("detail").asText()).contains("2 ataques");
        hit(token, orc, "Golpe extra (Artes Marciais)", 200);
        assertThat(blocked(token, "Golpe extra (Artes Marciais)")).contains("ação bônus já foi usada");

        // Desfazer devolve o golpe; no próximo turno tudo volta
        call(HttpMethod.POST, scene + "/undo", 200, "");
        assertThat(blocked(token, "Golpe extra (Artes Marciais)")).isNull();
        call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
        assertThat(blocked(token, "Bordão")).isNull(); // fora do turno: reação
        hit(token, orc, "Bordão", 200);
        assertThat(blocked(token, "Bordão")).isEqualTo("A reação já foi usada");
        call(HttpMethod.POST, scene + "/combat/end", 200, "");
        start(orc, 20, token, 1);
        assertThat(blocked(token, "Bordão")).isNull();
        call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
        assertThat(blocked(token, "Bordão")).isNull();
    }

    @Test
    void flurrySpendsOneKiForTwoStrikes() throws Exception {
        String token = place(create("Kael", "MONGE", 2, ""), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 50);
        start(token, 20, orc, 1);
        hit(token, orc, "Ataque desarmado", 200);
        hit(token, orc, "Rajada de Golpes", 200);
        hit(token, orc, "Rajada de Golpes", 200);
        assertThat(actions(token).at("/turn/ki").asInt()).isEqualTo(1);
        assertThat(blocked(token, "Rajada de Golpes")).isNotNull();
        // A ação extra (Surto de Ação, Velocidade) é liberada pelo Mestre
        assertThat(blocked(token, "Ataque desarmado")).isEqualTo("O ataque deste turno já foi feito");
        action(token, "EXTRA_ACTION", 200);
        assertThat(blocked(token, "Ataque desarmado")).isNull();
    }

    @Test
    void boardTellsHowACharacterLooks() throws Exception {
        String token = place(create("Thorin", "GUERREIRO", 5, "\"race\":\"ANAO_DA_MONTANHA\",\"weapons\":[\"machado-de-batalha\"],\"shield\":true"), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 50);
        for (String view : new String[]{scene, scene + "/display"}) {
            JsonNode looks = call(HttpMethod.GET, view, 200, "").get("looks");
            assertThat(looks.at("/" + token + "/text").asText()).isEqualTo("Anão da montanha, Guerreiro");
            assertThat(looks.at("/" + token + "/weapon").asText()).isEqualTo("machado-de-batalha");
            assertThat(looks.at("/" + token + "/shield").asBoolean()).isTrue();
            assertThat(looks.has(orc)).isFalse();
        }
    }

    @Test
    void sheetRefusesWhatTheClassCannotUse() throws Exception {
        assertThat(refused("MONGE", "\"weapons\":[\"espada-grande\"]")).contains("Monge não tem proficiência com Espada Grande");
        assertThat(refused("MAGO", "\"armor\":\"PLACAS\"")).contains("armaduras pesadas");
        assertThat(refused("CLERIGO", "\"spells\":[\"bola-de-fogo\"]")).contains("não está na lista de Clérigo");
        assertThat(refused("MAGO", "\"spells\":[\"desejo\"]")).contains("chega ao 3º");
        assertThat(refused("GUERREIRO", "\"spells\":[\"luz\"]")).contains("não conjura");
        // Exceções: raça, talento e domínio
        create("Elfa", "MAGO", 5, "\"race\":\"ALTO_ELFO\",\"weapons\":[\"espada-longa\"]");
        create("Talento", "MONGE", 5, "\"extraWeapons\":[\"espada-grande\"],\"weapons\":[\"espada-grande\"]");
        create("Domínio", "CLERIGO", 5, "\"anySpell\":true,\"spells\":[\"bola-de-fogo\"]");
    }

    @Test
    void checkExplainsWhatAnUnsavedSheetCannotUse() throws Exception {
        JsonNode check = call(HttpMethod.POST, campaign + "/characters/check", 200,
                sheet("Kael", "MONGE", 5, "\"weapons\":[\"espada-grande\"]"));
        assertThat(check.get("violations")).hasSize(1);
        assertThat(check.at("/weapons/espada-grande").asText()).contains("proficiência");
        assertThat(check.get("weapons").has("bordao")).isFalse();
        assertThat(check.at("/spells/luz").asText()).contains("não conjura");
        assertThat(check.get("suggestedHitPoints").asInt()).isEqualTo(33); // 9 + 4 × 6
        assertThat(call(HttpMethod.GET, campaign + "/characters", 200, "")).isEmpty();
    }

    @Test
    void derivedValuesFollowTheClass() throws Exception {
        JsonNode monk = character(create("Kael", "MONGE", 6, ""));
        assertThat(monk.at("/derived/armorClass").asInt()).isEqualTo(15); // 10 + DES 3 + SAB 2
        assertThat(monk.at("/derived/speedM").asDouble()).isEqualTo(13.5);
        assertThat(monk.at("/derived/kiMax").asInt()).isEqualTo(6);
        JsonNode knight = character(create("Bran", "GUERREIRO", 11,
                "\"armor\":\"COTA_DE_MALHA\",\"shield\":true,\"fightingStyle\":\"DEFESA\",\"skills\":[\"PERCEPCAO\"]"));
        assertThat(knight.at("/derived/armorClass").asInt()).isEqualTo(19);
        assertThat(knight.at("/derived/speedM").asDouble()).isEqualTo(6); // FOR 10 abaixo de 13
        assertThat(knight.at("/derived/attacksPerAction").asInt()).isEqualTo(3);
        assertThat(knight.at("/derived/passivePerception").asInt()).isEqualTo(16);
    }

    @Test
    void defeatedFoesGiveExperienceAndTheCharacterLevelsUp() throws Exception {
        String a = create("Kael", "MONGE", 1, "");
        String b = create("Lia", "GUERREIRO", 1, "");
        String token = place(a, 0.75, 0.75);
        place(b, 0.75, 3.75);
        String ogre = enemy("Ogro", 9.75, 700, 20);
        assertThat(call(HttpMethod.GET, scene + "/experience", 200, "").get("total").asInt()).isZero();
        call(HttpMethod.POST, scene + "/tokens/" + ogre + "/hit-points", 200, "{\"delta\":-20}");
        assertThat(call(HttpMethod.GET, scene + "/experience", 200, "").get("total").asInt()).isEqualTo(700);
        String award = "{\"total\":700,\"characterIds\":[\"%s\",\"%s\"],\"foeIds\":[\"%s\"]}".formatted(a, b, ogre);
        call(HttpMethod.POST, scene + "/experience", 200, award);
        call(HttpMethod.POST, scene + "/experience", 409, award);
        assertThat(character(a).get("experience").asInt()).isEqualTo(350);
        assertThat(character(a).get("canLevelUp").asBoolean()).isTrue();

        JsonNode next = call(HttpMethod.GET, "/api/v1/characters/" + a + "/level-up", 200, "");
        assertThat(next.get("hitDie").asInt()).isEqualTo(8);
        assertThat(next.get("features").toString()).contains("Movimento Sem Armadura");
        call(HttpMethod.POST, "/api/v1/characters/" + a + "/level-up", 409, "{\"hitDie\":9}");
        call(HttpMethod.POST, "/api/v1/characters/" + a + "/level-up", 409, "{\"hitDie\":6,\"increases\":{\"DES\":2}}");
        JsonNode grown = call(HttpMethod.POST, "/api/v1/characters/" + a + "/level-up", 200, "{\"hitDie\":6}");
        assertThat(grown.get("level").asInt()).isEqualTo(2);
        assertThat(grown.at("/sheet/maxHitPoints").asInt()).isEqualTo(37); // 30 + 6 + CON 1
        assertThat(token(call(HttpMethod.GET, scene, 200, ""), token).get("hitPoints").asInt()).isEqualTo(37);
        call(HttpMethod.POST, "/api/v1/characters/" + a + "/level-up", 409, "{}");
    }

    @Test
    void abilityIncreaseRaisesHitPointsOfEveryLevel() throws Exception {
        String id = create("Bran", "GUERREIRO", 3, "");
        call(HttpMethod.POST, "/api/v1/characters/" + id + "/experience", 200, "{\"amount\":5000}");
        JsonNode grown = call(HttpMethod.POST, "/api/v1/characters/" + id + "/level-up", 200, "{\"increases\":{\"CON\":2}}");
        assertThat(grown.at("/sheet/abilities/constitution").asInt()).isEqualTo(14);
        assertThat(grown.at("/sheet/maxHitPoints").asInt()).isEqualTo(41); // 30 + (6 + 2) + 3 níveis anteriores
    }

    @Test
    void theSheetSurvivesTheMapAndCarriesWounds() throws Exception {
        String id = create("Kael", "MONGE", 5, "");
        String token = place(id, 0.75, 0.75);
        call(HttpMethod.POST, scene + "/tokens/" + token + "/hit-points", 200, "{\"delta\":-12}");
        String first = scene;
        scene = newScene();
        JsonNode board = call(HttpMethod.POST, scene + "/characters", 201, at(id, 3, 3));
        assertThat(board.at("/tokens/0/hitPoints").asInt()).isEqualTo(18);
        assertThat(call(HttpMethod.GET, first, 200, "").get("tokens")).isEmpty();
        call(HttpMethod.POST, scene + "/characters", 409, at(id, 3, 3));
        call(HttpMethod.DELETE, scene, 204, "");
        assertThat(character(id).get("hitPoints").asInt()).isEqualTo(18);
        assertThat(character(id).get("location").isNull()).isTrue();

        // Editar a ficha com o personagem em cena atualiza o token
        scene = newScene();
        place(id, 3, 3);
        call(HttpMethod.PUT, "/api/v1/characters/" + id, 200, sheet("Kael, o Rubro", "MONGE", 5, "\"armorClassOverride\":19"));
        board = call(HttpMethod.GET, scene, 200, "");
        assertThat(board.at("/tokens/0/name").asText()).isEqualTo("Kael, o Rubro");
        assertThat(board.at("/tokens/0/armorClass").asInt()).isEqualTo(19);
        assertThat(board.at("/tokens/0/hitPoints").asInt()).isEqualTo(18);
        call(HttpMethod.DELETE, "/api/v1/characters/" + id, 204, "");
        assertThat(call(HttpMethod.GET, scene, 200, "").get("tokens")).isEmpty();
    }

    @Test
    void forgedWeaponSpellAndAttackWorkInTheSheetAndInCombat() throws Exception {
        String sword = call(HttpMethod.POST, campaign + "/homebrew/weapons", 201, """
                {"name":"Lâmina Lunar","martial":true,"dice":"1d8","damageType":"cortante","magicBonus":1,"extraDice":"1d6",
                 "extraDamageType":"radiante","classes":["Guerreiro"]}""").get("id").asText();
        String spell = call(HttpMethod.POST, campaign + "/homebrew/spells", 201, """
                {"name":"Chuva de Sangue","level":1,"school":"Evocação","castingTime":"1 ação","rangeM":18,"duration":"Instantânea",
                 "classes":["Mago"],"shape":"SPHERE","sizeM":3,"saveAbility":"DES","halfOnSave":true,"dice":"3d6",
                 "damageType":"necrótico","description":"Uma chuva rubra cai."}""").get("id").asText();
        String attack = call(HttpMethod.POST, campaign + "/homebrew/attacks", 201, """
                {"name":"Sopro Rubro","ability":"CON","proficient":true,"dice":"2d6","damageType":"fogo","rangeM":9,
                 "bonusAction":true,"classes":[],"minLevel":5}""").get("id").asText();
        call(HttpMethod.POST, campaign + "/homebrew/attacks", 409, "{\"name\":\"Sem alcance\",\"classes\":[],\"minLevel\":1}");

        assertThat(refused("MONGE", "\"weapons\":[\"" + sword + "\"]")).contains("só para Guerreiro");
        String fighter = place(create("Bran", "GUERREIRO", 5, "\"weapons\":[\"%s\"],\"attacks\":[\"%s\"]".formatted(sword, attack)), 0.75, 0.75);
        JsonNode option = option(fighter, "Lâmina Lunar");
        assertThat(option.at("/attack/dice").asText()).isEqualTo("1d8 + 1d6");
        assertThat(option.at("/attack/attackBonus").asInt()).isEqualTo(4); // FOR 0 + proficiência 3 + 1
        assertThat(option(fighter, "Sopro Rubro").get("economy").asText()).isEqualTo("BONUS");

        String mage = place(create("Olive", "MAGO", 1, "\"spells\":[\"" + spell + "\"]"), 0.75, 6.75);
        String orc = enemy("Orc", 9.75, 0, 20);
        JsonNode board = call(HttpMethod.POST, scene + "/spell", 200, ("{\"casterId\":\"%s\",\"spellId\":\"%s\",\"slotLevel\":1,"
                + "\"spendSlot\":true,\"x\":9.75,\"y\":0.75,\"saves\":{\"%s\":1},\"dice\":11}").formatted(mage, spell, orc));
        assertThat(token(board, orc).get("hitPoints").asInt()).isEqualTo(9);

        // Apagar da forja não quebra a ficha
        call(HttpMethod.DELETE, campaign + "/homebrew/" + sword, 204, "");
        assertThat(actions(fighter).get("attacks").toString()).doesNotContain("Lâmina Lunar").contains("Sopro Rubro");
    }

    @Test
    void castingUsesTheActionAndRogueDashesWithTheBonusAction() throws Exception {
        String mage = place(create("Olive", "MAGO", 5, "\"spells\":[\"raio-de-fogo\",\"voo\"]"), 0.75, 0.75);
        String orc = enemy("Orc", 9.75, 0, 50);
        String rogue = place(create("Nix", "LADINO", 2, "\"weapons\":[\"adaga\",\"espada-curta\"]"), 8.25, 3.75);
        start(mage, 20, rogue, 10);
        String bolt = "{\"attackerId\":\"%s\",\"targetId\":\"%s\",\"spellId\":\"raio-de-fogo\",\"cover\":\"NONE\",\"d20\":[2]}".formatted(mage, orc);
        call(HttpMethod.POST, scene + "/attack", 200, bolt);
        assertThat(actions(mage).at("/spells/1/blocked").asText()).contains("ação deste turno");
        action(mage, "DASH", 409);
        call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
        action(rogue, "DISENGAGE", 200); // Ação Ardilosa
        assertThat(blocked(rogue, "Adaga")).isNull();
        assertThat(blocked(rogue, "Adaga (segunda arma)")).isNotNull();
        action(rogue, "DODGE", 200);
        action(rogue, "DASH", 409);
    }

    private String refused(String type, String extra) throws Exception {
        return call(HttpMethod.POST, campaign + "/characters", 409, sheet("X", type, 5, extra)).get("detail").asText();
    }

    private String create(String name, String type, int level, String extra) throws Exception {
        return call(HttpMethod.POST, campaign + "/characters", 201, sheet(name, type, level, extra)).get("id").asText();
    }

    private static String sheet(String name, String type, int level, String extra) {
        return """
                {"level":%d,"experience":0,"sheet":{"name":"%s","characterClass":"%s","icon":"sword","maxHitPoints":30,"speedM":9,
                 "abilities":{"strength":10,"dexterity":16,"constitution":12,"intelligence":16,"wisdom":14,"charisma":10}%s}}"""
                .formatted(level, name, type, extra.isEmpty() ? "" : "," + extra);
    }

    private JsonNode character(String id) throws Exception {
        return call(HttpMethod.GET, "/api/v1/characters/" + id, 200, "");
    }

    private static String at(String id, double x, double y) {
        return "{\"characterId\":\"" + id + "\",\"x\":" + x + ",\"y\":" + y + "}";
    }

    private String place(String id, double x, double y) throws Exception {
        JsonNode tokens = call(HttpMethod.POST, scene + "/characters", 201, at(id, x, y)).get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
    }

    private String enemy(String name, double x, int xp, int hp) throws Exception {
        JsonNode tokens = call(HttpMethod.POST, scene + "/tokens", 201, """
                {"x":%s,"y":0.75,"sheet":{"name":"%s","kind":"ENEMY","size":"MEDIUM","icon":"axe","maxHitPoints":%d,"armorClass":13,
                 "speedM":9,"experiencePoints":%d,"abilities":{"strength":10,"dexterity":10,"constitution":10,"intelligence":10,
                 "wisdom":10,"charisma":10}}}""".formatted(x, name, hp, xp)).get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
    }

    private void start(String a, int ia, String b, int ib) throws Exception {
        call(HttpMethod.POST, scene + "/combat/start", 200, "{\"initiatives\":{\"%s\":%d,\"%s\":%d}}".formatted(a, ia, b, ib));
    }

    private void action(String token, String action, int status) throws Exception {
        call(HttpMethod.POST, scene + "/tokens/" + token + "/turn-action", status, "{\"action\":\"" + action + "\"}");
    }

    private JsonNode actions(String token) throws Exception {
        return call(HttpMethod.GET, scene + "/tokens/" + token + "/actions", 200, "");
    }

    private int indexOf(String token, String name) throws Exception {
        JsonNode all = actions(token).get("attacks");
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).at("/attack/name").asText().equals(name)) {
                return i;
            }
        }
        throw new AssertionError(name + " não está em " + all);
    }

    private JsonNode option(String token, String name) throws Exception {
        return actions(token).get("attacks").get(indexOf(token, name));
    }

    private String blocked(String token, String name) throws Exception {
        return option(token, name).get("blocked").textValue();
    }

    /** Acerta com 15 e causa 1 no dado. */
    private JsonNode hit(String token, String target, String name, int status) throws Exception {
        return call(HttpMethod.POST, scene + "/attack", status,
                "{\"attackerId\":\"%s\",\"targetId\":\"%s\",\"attack\":%d,\"cover\":\"NONE\",\"d20\":[15],\"damageDice\":1}"
                        .formatted(token, target, indexOf(token, name)));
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
