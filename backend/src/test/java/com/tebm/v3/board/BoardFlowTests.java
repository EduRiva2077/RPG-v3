package com.tebm.v3.board;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Percorre a mesa pela API: campanha, cena, tokens, movimento, turnos e desfazer. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:boarddb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class BoardFlowTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String campaign;
    private String scene;

    @BeforeEach
    void createScene() throws Exception {
        campaign = "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201,
                "{\"name\":\"Lua de Sangue\"}").get("id").asText();
        scene = newScene(true);
    }

    @Test
    void gridMovementSnapsAndDiagonalCostsOneSquare() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        JsonNode move = preview(hero, 3.9, 3.6, "PLAY");
        assertThat(move.get("x").asDouble()).isEqualTo(3.75);
        assertThat(move.get("y").asDouble()).isEqualTo(3.75);
        assertThat(move.get("distanceM").asDouble()).isEqualTo(3);
        assertThat(move.get("allowed").asBoolean()).isTrue();
    }

    @Test
    void campaignCanBeRenamedAndDeleted() throws Exception {
        assertThat(call(HttpMethod.PUT, campaign, 200, "{\"name\":\" Lua Nova \"}").get("name").asText()).isEqualTo("Lua Nova");
        call(HttpMethod.PUT, campaign, 400, "{\"name\":\"  \"}");
        assertThat(call(HttpMethod.GET, campaign, 200, "").get("name").asText()).isEqualTo("Lua Nova");

        call(HttpMethod.DELETE, campaign, 204, "");
        call(HttpMethod.GET, campaign, 404, "");
        call(HttpMethod.DELETE, campaign, 404, "");
    }

    @Test
    void withoutGridDistanceIsAStraightLine() throws Exception {
        scene = newScene(false);
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 2, 2);
        JsonNode move = preview(hero, 5, 6, "PLAY");
        assertThat(move.get("x").asDouble()).isEqualTo(5);
        assertThat(move.get("distanceM").asDouble()).isEqualTo(5);
    }

    @Test
    void combatChargesMovementAndUndoGivesItBack() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 12.75, 0.75);
        JsonNode board = start(hero, 18, orc, 9);
        assertThat(board.at("/scene/activeTokenId").asText()).isEqualTo(hero);

        board = move(hero, 6.75, 0.75, "PLAY", 200);
        assertThat(token(board, hero).get("movementUsedM").asDouble()).isEqualTo(6);

        JsonNode refused = move(hero, 6.75, 6.75, "PLAY", 409);
        assertThat(refused.get("detail").asText()).contains("Além do deslocamento");
        assertThat(move(orc, 9.75, 0.75, "PLAY", 409).get("detail").asText()).contains("Não é o turno");

        board = post("/undo", 200, "");
        assertThat(token(board, hero).get("x").asDouble()).isEqualTo(0.75);
        assertThat(token(board, hero).get("movementUsedM").asDouble()).isZero();
    }

    @Test
    void turnsSkipDefeatedMonstersAndUndoRestoresPreviousTurn() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String goblin = addToken("Goblin", "ENEMY", "SMALL", 6.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 12.75, 0.75);
        call(HttpMethod.POST, scene + "/combat/start", 200,
                "{\"initiatives\":{\"%s\":18,\"%s\":12,\"%s\":9}}".formatted(hero, goblin, orc));
        post("/tokens/" + goblin + "/hit-points", 200, "{\"delta\":-50}");

        JsonNode board = post("/combat/next-turn", 200, "");
        assertThat(board.at("/scene/activeTokenId").asText()).isEqualTo(orc);
        board = post("/combat/next-turn", 200, "");
        assertThat(board.at("/scene/activeTokenId").asText()).isEqualTo(hero);
        assertThat(board.at("/scene/round").asInt()).isEqualTo(2);
        board = post("/undo", 200, "");
        assertThat(board.at("/scene/activeTokenId").asText()).isEqualTo(orc);
        assertThat(board.at("/scene/round").asInt()).isEqualTo(1);
    }

    @Test
    void conditionsAndOccupiedSpaceRestrictPlayButNotTheMaster() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        addToken("Ogro", "ENEMY", "LARGE", 6, 6);
        assertThat(preview(hero, 5.25, 5.25, "PLAY").get("reason").asText()).contains("ocupado por Ogro");
        assertThat(preview(hero, 5.25, 5.25, "MASTER").get("allowed").asBoolean()).isTrue();

        conditions(hero, "\"CAIDO\"");
        assertThat(preview(hero, 3.75, 0.75, "PLAY").get("costM").asDouble()).isEqualTo(6);
        JsonNode board = conditions(hero, "\"CAIDO\",\"PARALISADO\"");
        assertThat(token(board, hero).get("conditions")).hasSize(2);
        assertThat(move(hero, 3.75, 0.75, "PLAY", 409).get("detail").asText()).contains("paralisado");
    }

    @Test
    void newTokensNeverStackAndStayInsideTheMap() throws Exception {
        addToken("A", "ENEMY", "MEDIUM", 0.75, 0.75);
        String b = addToken("B", "ENEMY", "LARGE", 0.75, 0.75);
        JsonNode token = token(call(HttpMethod.GET, scene, 200, ""), b);
        assertThat(Math.max(token.get("x").asDouble(), token.get("y").asDouble())).isGreaterThanOrEqualTo(3);
        String c = addToken("C", "ENEMY", "HUGE", 9999, 9999);
        token = token(call(HttpMethod.GET, scene, 200, ""), c);
        assertThat(token.get("x").asDouble()).isEqualTo(30 - 2.25);
        assertThat(token.get("y").asDouble()).isEqualTo(21 - 2.25);
    }

    @Test
    void displayHidesSecretsFromPlayers() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 6.75, 0.75);
        call(HttpMethod.PUT, scene + "/tokens/" + orc, 200, sheet("Orc", "ENEMY", "MEDIUM", true));
        start(orc, 20, hero, 5);
        JsonNode display = call(HttpMethod.GET, scene + "/display", 200, "");
        assertThat(display.get("tokens")).hasSize(1);
        assertThat(display.get("turnOrder")).hasSize(1);
        assertThat(display.get("activeTokenId").isNull()).isTrue();
        assertThat(display.toString()).doesNotContain("Orc", "notes");
    }

    @Test
    void deletingActiveTokenPassesTheTurnAndSealsUndo() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 6.75, 0.75);
        start(orc, 20, hero, 5);
        JsonNode board = call(HttpMethod.DELETE, scene + "/tokens/" + orc, 200, "");
        assertThat(board.at("/scene/activeTokenId").asText()).isEqualTo(hero);
        assertThat(board.get("canUndo").asBoolean()).isFalse();
        post("/undo", 409, "");
        call(HttpMethod.DELETE, scene, 204, "");
        call(HttpMethod.GET, scene, 404, "");
    }

    @Test
    void uploadsAcceptOnlyRealImages() throws Exception {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0};
        MockHttpServletResponse ok = mvc.perform(multipart("/api/v1/assets")
                .file(new MockMultipartFile("file", "mapa.png", "image/png", png))).andReturn().getResponse();
        assertThat(ok.getStatus()).isEqualTo(201);
        String id = json.readTree(ok.getContentAsString()).get("id").asText();
        MockHttpServletResponse file = mvc.perform(request(HttpMethod.GET, "/api/v1/assets/" + id))
                .andReturn().getResponse();
        assertThat(file.getContentAsByteArray()).isEqualTo(png);
        assertThat(file.getContentType()).isEqualTo("image/png");
        assertThat(mvc.perform(multipart("/api/v1/assets").file(new MockMultipartFile("file", "x.png", "image/png",
                "<svg onload=alert(1)>".getBytes()))).andReturn().getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        call(HttpMethod.POST, "/api/v1/campaigns", 400, "{\"name\":\"  \"}");
        post("/combat/next-turn", 409, "");
        post("/combat/start", 409, "{\"initiatives\":{}}");
    }

    @Test
    void movementGoesAroundEnemiesAndPaysForDifficultTerrain() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 3.75);
        addToken("Orc", "ENEMY", "MEDIUM", 2.25, 3.75);
        JsonNode move = preview(hero, 3.75, 3.75, "PLAY");
        assertThat(move.get("allowed").asBoolean()).isTrue();
        assertThat(move.get("path")).hasSize(3);
        assertThat(move.at("/path/1/y").asDouble()).isNotEqualTo(3.75);

        // Coluna 5 inteira vira terreno difícil (20 colunas, 14 linhas): não há como contornar
        StringBuilder column = new StringBuilder();
        for (int row = 0; row < 14; row++) {
            column.append(row == 0 ? "" : ",").append(row * 20 + 5);
        }
        JsonNode board = post("/cells", 200, "{\"layer\":\"DIFFICULT\",\"on\":true,\"cells\":[" + column + "]}");
        assertThat(board.at("/scene/difficult").asText()).isNotEmpty();
        move = preview(hero, 9.75, 3.75, "PLAY");
        assertThat(move.get("distanceM").asDouble()).isEqualTo(9);
        assertThat(move.get("costM").asDouble()).isEqualTo(10.5);
        assertThat(post("/undo", 200, "").at("/scene/difficult").asText()).isEmpty();
    }

    @Test
    void leavingReachWarnsAboutOpportunityAttackUnlessDisengaged() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 2.25, 0.75);
        start(hero, 18, orc, 9);
        assertThat(preview(hero, 0.75, 6.75, "PLAY").at("/warnings/0").asText()).contains("oportunidade de Orc");
        assertThat(preview(hero, 2.25, 2.25, "PLAY").get("warnings")).isEmpty();
        post("/tokens/" + hero + "/turn-action", 200, "{\"action\":\"DISENGAGE\"}");
        assertThat(preview(hero, 0.75, 6.75, "PLAY").get("warnings")).isEmpty();
        JsonNode board = post("/tokens/" + hero + "/turn-action", 200, "{\"action\":\"DASH\"}");
        assertThat(token(board, hero).get("speedM").asDouble()).isEqualTo(18);
    }

    @Test
    void standingUpCostsHalfTheSpeed() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 9.75, 0.75);
        start(hero, 18, orc, 9);
        conditions(hero, "\"CAIDO\"");
        JsonNode board = post("/tokens/" + hero + "/turn-action", 200, "{\"action\":\"STAND_UP\"}");
        assertThat(token(board, hero).get("conditions")).isEmpty();
        assertThat(token(board, hero).get("movementUsedM").asDouble()).isEqualTo(4.5);
    }

    @Test
    void weaponAttackUsesSheetRangeAndArmorClass() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 2.25, 0.75);
        // FOR 16 (+3), nível 5 (+3)
        call(HttpMethod.PUT, scene + "/tokens/" + hero, 200, fighter());
        assertThat(call(HttpMethod.GET, scene + "/tokens/" + hero + "/actions", 200, "").at("/attacks/0/attack/attackBonus").asInt())
                .isEqualTo(6);
        assertThat(attack(hero, orc, 0, "").at("/preview/mode").asText()).isEqualTo("NORMAL");
        assertThat(attack(hero, orc, 0, ",\"d20\":[8]").at("/roll/hit").asBoolean()).isTrue(); // 14 contra CA 14
        JsonNode miss = attack(hero, orc, 0, ",\"d20\":[7]");
        assertThat(miss.at("/roll/hit").asBoolean()).isFalse();
        assertThat(miss.at("/board/chronicle/0/message").asText()).contains("errou");

        JsonNode critical = attack(hero, orc, 0, ",\"d20\":[20]");
        assertThat(critical.at("/roll/dice").asText()).isEqualTo("2d8");
        assertThat(critical.get("board").isNull()).isTrue();
        JsonNode done = attack(hero, orc, 0, ",\"d20\":[20],\"damageDice\":9");
        assertThat(done.get("damage").asInt()).isEqualTo(12);
        assertThat(token(done.get("board"), orc).get("hitPoints").asInt()).isEqualTo(8);
        assertThat(token(post("/undo", 200, ""), orc).get("hitPoints").asInt()).isEqualTo(20);
    }

    @Test
    void attackRollModeFollowsConditionsAndDistance() throws Exception {
        String hero = addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 2.25, 0.75);
        String far = addToken("Goblin", "ENEMY", "SMALL", 27.75, 0.75);
        call(HttpMethod.PUT, scene + "/tokens/" + hero, 200, fighter());
        // índices: 0 espada, 1 espada com duas mãos, 2 arco curto, 3 desarmado
        assertThat(attack(hero, orc, 2, "").at("/preview/mode").asText()).isEqualTo("DISADVANTAGE");
        assertThat(attack(hero, far, 0, "").at("/preview/reason").asText()).isEqualTo("Fora de alcance");
        JsonNode longShot = attack(hero, far, 2, "");
        assertThat(longShot.at("/preview/notes").toString()).contains("alcance longo", "inimigo ao lado");
        conditions(orc, "\"PARALISADO\"");
        assertThat(attack(hero, orc, 0, "").at("/preview/mode").asText()).isEqualTo("ADVANTAGE");
        assertThat(attack(hero, orc, 0, ",\"d20\":[5,12]").at("/roll/critical").asBoolean()).isTrue();
    }

    @Test
    void fireballHitsTheAreaAndSpendsASlot() throws Exception {
        String mage = addToken("Olive", "PLAYER", "MEDIUM", 0.75, 0.75);
        String a = addToken("Orc", "ENEMY", "MEDIUM", 15.75, 9.75);
        String b = addToken("Goblin", "ENEMY", "SMALL", 18.75, 9.75);
        String away = addToken("Lobo", "ENEMY", "MEDIUM", 27.75, 18.75);
        call(HttpMethod.PUT, scene + "/tokens/" + mage, 200, mage());
        String cast = "{\"casterId\":\"%s\",\"spellId\":\"bola-de-fogo\",\"slotLevel\":4,\"spendSlot\":true,\"x\":15.75,\"y\":9.75"
                .formatted(mage);
        JsonNode preview = post("/spell/preview", 200, cast + "}");
        assertThat(preview.get("targets")).hasSize(2);
        assertThat(preview.get("dice").asText()).isEqualTo("9d6");
        assertThat(preview.get("saveDc").asInt()).isEqualTo(15); // 8 + INT 18 (+4) + proficiência 3
        post("/spell", 409, cast + ",\"saves\":{},\"dice\":30}");
        JsonNode denied = post("/spell", 409, cast + ",\"saves\":{\"%s\":5,\"%s\":19},\"dice\":30}".formatted(a, b));
        assertThat(denied.get("detail").asText()).contains("não tem espaço de 4º nível");

        cast = cast.replace("\"slotLevel\":4", "\"slotLevel\":3");
        JsonNode board = post("/spell", 200, cast + ",\"saves\":{\"%s\":5,\"%s\":19},\"dice\":18}".formatted(a, b));
        assertThat(token(board, a).get("hitPoints").asInt()).isEqualTo(2);
        assertThat(token(board, b).get("hitPoints").asInt()).isEqualTo(11);
        assertThat(token(board, away).get("hitPoints").asInt()).isEqualTo(20);
        assertThat(token(board, mage).at("/slots/2/used").asInt()).isEqualTo(1);
        board = post("/undo", 200, "");
        assertThat(token(board, a).get("hitPoints").asInt()).isEqualTo(20);
        assertThat(token(board, mage).at("/slots/2/used").asInt()).isZero();
    }

    @Test
    void damageThreatensConcentrationAndZeroHitPointsStartsDeathSaves() throws Exception {
        String mage = addToken("Olive", "PLAYER", "MEDIUM", 0.75, 0.75);
        call(HttpMethod.PUT, scene + "/tokens/" + mage, 200, mage());
        JsonNode board = post("/spell", 200, ("{\"casterId\":\"%s\",\"spellId\":\"voo\",\"slotLevel\":3,\"spendSlot\":true,"
                + "\"x\":0.75,\"y\":0.75,\"targetIds\":[\"%s\"]}").formatted(mage, mage));
        assertThat(token(board, mage).get("concentration").asText()).isEqualTo("Voo");
        board = post("/tokens/" + mage + "/hit-points", 200, "{\"delta\":-4}");
        assertThat(token(board, mage).get("concentrationDc").asInt()).isEqualTo(10);
        board = post("/tokens/" + mage + "/concentration", 200, "{\"d20\":3}");
        assertThat(token(board, mage).get("concentration").isNull()).isTrue();

        post("/tokens/" + mage + "/hit-points", 200, "{\"delta\":-16}");
        post("/tokens/" + mage + "/death-save", 200, "{\"d20\":1}");
        board = post("/tokens/" + mage + "/death-save", 200, "{\"d20\":12}");
        assertThat(token(board, mage).get("deathFailures").asInt()).isEqualTo(2);
        assertThat(token(board, mage).get("deathSuccesses").asInt()).isEqualTo(1);
        board = post("/tokens/" + mage + "/death-save", 200, "{\"d20\":20}");
        assertThat(token(board, mage).get("hitPoints").asInt()).isEqualTo(1);
        assertThat(token(board, mage).get("deathFailures").asInt()).isZero();
    }

    @Test
    void fogHidesEnemiesFromThePlayersScreen() throws Exception {
        addToken("Laufey", "PLAYER", "MEDIUM", 0.75, 0.75);
        addToken("Orc", "ENEMY", "MEDIUM", 9.75, 0.75);
        call(HttpMethod.PUT, scene + "/fog", 200, "{\"enabled\":true}");
        post("/present", 200, "");
        JsonNode display = call(HttpMethod.GET, "/api/v1/display", 200, "");
        assertThat(display.get("tokens")).hasSize(1);
        post("/cells", 200, "{\"layer\":\"FOG\",\"on\":true,\"cells\":[6]}");
        assertThat(call(HttpMethod.GET, "/api/v1/display", 200, "").get("tokens")).hasSize(2);
        post("/undo", 200, "");
        assertThat(call(HttpMethod.GET, "/api/v1/display", 200, "").get("tokens")).hasSize(1);
    }

    @Test
    void alliesTravelBetweenScenesOfTheCampaign() throws Exception {
        String hero = addToken("Laufey", "ALLY", "MEDIUM", 0.75, 0.75);
        post("/tokens/" + hero + "/hit-points", 200, "{\"delta\":-5}");
        scene = newScene(true);
        String here = scene.substring(scene.lastIndexOf('/') + 1);
        JsonNode list = call(HttpMethod.GET, campaign + "/travelers?exceptScene=" + here, 200, "");
        assertThat(list).hasSize(1);
        JsonNode board = post("/tokens/import", 201, "{\"tokenId\":\"%s\",\"x\":3,\"y\":3}".formatted(hero));
        assertThat(board.at("/tokens/0/hitPoints").asInt()).isEqualTo(15);
        assertThat(call(HttpMethod.GET, campaign + "/travelers?exceptScene=" + here, 200, "")).isEmpty();
    }

    @Test
    void oracleQuotesTheBookAndCampaignRulingsComeFirst() throws Exception {
        JsonNode answer = ask("Quanto de bônus na CA dá a meia-cobertura?");
        assertThat(answer.get("verdict").asText()).isEqualTo("RULE_FOUND");
        assertThat(answer.at("/passages/0/title").asText()).isEqualTo("Cobertura");
        assertThat(answer.at("/passages/0/page").asInt()).isEqualTo(196);
        assertThat(ask("xyzzy plugh frobnicar").get("verdict").asText()).isEqualTo("NOT_FOUND");
        call(HttpMethod.POST, campaign + "/rulings", 201,
                "{\"title\":\"Espada longa arremessada\",\"ruling\":\"Alcance de 6 m, usa Força e causa 1d6.\"}");
        answer = ask("Posso arremessar minha espada longa?");
        assertThat(answer.get("verdict").asText()).isEqualTo("CAMPAIGN_RULE");
        assertThat(answer.at("/rulings/0/ruling").asText()).contains("6 m");
    }

    private JsonNode ask(String question) throws Exception {
        return call(HttpMethod.POST, campaign + "/oracle", 200, "{\"question\":\"" + question + "\"}");
    }

    @Test
    void theLastBlowIsStagedWithoutBetrayingHiddenTokens() throws Exception {
        String hero = post("/tokens", 201, "{\"sheet\":%s,\"x\":3.75,\"y\":3.75}".formatted(fighter())).at("/tokens/0/id").asText();
        String orc = addToken("Orc", "ENEMY", "MEDIUM", 5.25, 3.75);
        assertThat(call(HttpMethod.GET, scene, 200, "").get("cue").isNull()).isTrue();

        JsonNode cue = attack(hero, orc, 0, ",\"d20\":[20],\"damageDice\":3").at("/board/cue");
        assertThat(cue.get("kind").asText()).isEqualTo("MELEE");
        assertThat(cue.get("actorId").asText()).isEqualTo(hero);
        assertThat(cue.at("/targets/0/outcome").asText()).isEqualTo("CRITICAL");
        assertThat(call(HttpMethod.GET, scene + "/display", 200, "").at("/cue/id")).isEqualTo(cue.get("id"));

        assertThat(attack(hero, orc, 0, ",\"d20\":[1]").at("/board/cue/targets/0/outcome").asText()).isEqualTo("MISS");
        call(HttpMethod.PUT, scene + "/fog", 200, "{\"enabled\":true}");
        JsonNode shown = call(HttpMethod.GET, scene + "/display", 200, "").get("cue");
        assertThat(shown.get("targets")).isEmpty();
        assertThat(shown.toString()).doesNotContain(orc);

        assertThat(post("/undo", 200, "").get("cue").isNull()).isTrue();
    }

    private JsonNode attack(String attacker, String target, int index, String extra) throws Exception {
        return post("/attack", 200, "{\"attackerId\":\"%s\",\"targetId\":\"%s\",\"attack\":%d,\"cover\":\"NONE\"%s}"
                .formatted(attacker, target, index, extra));
    }

    private static String fighter() {
        return sheet("Laufey", "PLAYER", "MEDIUM", false).replaceFirst("\\{",
                "{\"level\":5,\"characterClass\":\"GUERREIRO\",\"weapons\":[\"espada-longa\",\"arco-curto\"],");
    }

    private static String mage() {
        return sheet("Olive", "PLAYER", "MEDIUM", false).replace("\"intelligence\":10", "\"intelligence\":18")
                .replaceFirst("\\{", "{\"level\":5,\"characterClass\":\"MAGO\",\"spells\":[\"bola-de-fogo\",\"voo\"],");
    }

    private String newScene(boolean grid) throws Exception {
        return "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Cripta\",\"terrain\":\"STONE\",\"widthM\":30,\"heightM\":21,\"gridEnabled\":" + grid + "}")
                .get("id").asText();
    }

    private String addToken(String name, String kind, String size, double x, double y) throws Exception {
        JsonNode tokens = post("/tokens", 201, "{\"sheet\":" + sheet(name, kind, size, false)
                + ",\"x\":" + x + ",\"y\":" + y + "}").get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
    }

    private static String sheet(String name, String kind, String size, boolean hidden) {
        return """
                {"name":"%s","kind":"%s","size":"%s","icon":"sword","hidden":%s,"maxHitPoints":20,"armorClass":14,
                 "speedM":9,"notes":"segredo","abilities":{"strength":16,"dexterity":9,"constitution":10,
                 "intelligence":10,"wisdom":10,"charisma":10}}""".formatted(name, kind, size, hidden);
    }

    private JsonNode start(String a, int ia, String b, int ib) throws Exception {
        return post("/combat/start", 200, "{\"initiatives\":{\"%s\":%d,\"%s\":%d}}".formatted(a, ia, b, ib));
    }

    private JsonNode conditions(String token, String list) throws Exception {
        return call(HttpMethod.PUT, scene + "/tokens/" + token + "/conditions", 200,
                "{\"conditions\":[" + list + "]}");
    }

    private JsonNode preview(String token, double x, double y, String mode) throws Exception {
        return post("/tokens/" + token + "/position/preview", 200, position(x, y, mode));
    }

    private JsonNode move(String token, double x, double y, String mode, int status) throws Exception {
        return call(HttpMethod.PATCH, scene + "/tokens/" + token + "/position", status, position(x, y, mode));
    }

    private static String position(double x, double y, String mode) {
        return "{\"x\":" + x + ",\"y\":" + y + ",\"mode\":\"" + mode + "\"}";
    }

    private static JsonNode token(JsonNode board, String id) {
        for (JsonNode t : board.get("tokens")) {
            if (t.get("id").asText().equals(id)) {
                return t;
            }
        }
        throw new AssertionError("token ausente: " + id);
    }

    private JsonNode post(String path, int status, String body) throws Exception {
        return call(HttpMethod.POST, scene + path, status, body);
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = mvc.perform(request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }
}
