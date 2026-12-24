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
