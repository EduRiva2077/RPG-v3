package com.tebm.v3.puzzle;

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
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Puzzles, cartões e câmera da tela dos jogadores pela API. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:puzzledb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class PuzzleFlowTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String scene;

    @BeforeEach
    void setUp() throws Exception {
        String campaign = call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Puzzles\"}").get("id").asText();
        scene = "/api/v1/scenes/" + call(HttpMethod.POST, "/api/v1/campaigns/" + campaign + "/scenes", 201,
                "{\"name\":\"Cripta\",\"terrain\":\"STONE\",\"widthM\":30,\"heightM\":21,\"gridEnabled\":true}").get("id").asText();
    }

    @Test
    void riddleOpensTheDoorAndPlayersNeverSeeTheAnswer() throws Exception {
        String door = call(HttpMethod.POST, scene + "/props", 201, "{\"type\":\"PORTA\",\"x\":5,\"y\":5,\"angle\":0,\"open\":false}")
                .at("/scene/props/0/id").asText();
        String id = create("""
                {"title":"A esfinge","kind":"ENIGMA","text":"O que te segue?","answers":["A sombra"],"maxAttempts":2,"failure":"Dardos!",
                 "reward":"Ouro","propId":"%s","hints":[{"text":"Some no escuro","dc":12},{"text":"Imita você"}]}""".formatted(door));
        assertThat(display().get("puzzle").isNull()).isTrue();
        post(id, "/hint", "{}", 200);
        call(HttpMethod.PUT, scene + "/puzzles/" + id + "/shown", 200, "{\"shown\":true}");
        String seen = display().get("puzzle").toString();
        assertThat(seen).contains("O que te segue?").contains("Some no escuro")
                .doesNotContain("A sombra").doesNotContain("Imita você").doesNotContain("Dardos").doesNotContain("Ouro");

        post(id, "/attempt", "{\"text\":\"o medo\"}", 200);
        assertThat(display().at("/puzzle/attemptsLeft").asInt()).isEqualTo(1);
        JsonNode board = post(id, "/attempt", "{\"text\":\"É a SOMBRA!\"}", 200);
        assertThat(board.at("/scene/puzzles/0/status").asText()).isEqualTo("SOLVED");
        assertThat(board.at("/scene/props/0/open").asBoolean()).isTrue();
        assertThat(post(id, "/attempt", "{\"text\":\"x\"}", 409).get("detail").asText()).contains("já foi resolvido");

        board = call(HttpMethod.POST, scene + "/undo", 200, "");
        assertThat(board.at("/scene/puzzles/0/status").asText()).isEqualTo("OPEN");
        assertThat(board.at("/scene/props/0/open").asBoolean()).isFalse();

        post(id, "/attempt", "{\"text\":\"o tempo\"}", 200);
        assertThat(post(id, "/attempt", "{\"text\":\"sombra\"}", 409).get("detail").asText()).contains("acabaram");
        post(id, "/reset", "{}", 200);
        assertThat(post(id, "/solve", "{}", 200).at("/scene/puzzles/0/status").asText()).isEqualTo("SOLVED");
    }

    @Test
    void sequenceGoesBackToTheStartOnAWrongStep() throws Exception {
        String id = create("{\"title\":\"Runas\",\"kind\":\"SEQUENCIA\",\"options\":[\"Lua\",\"Sol\",\"Mar\"],\"order\":[2,0,2]}");
        post(id, "/attempt", "{\"press\":2}", 200);
        assertThat(puzzle(post(id, "/attempt", "{\"press\":0}", 200)).get("entered").size()).isEqualTo(2);
        JsonNode p = puzzle(post(id, "/attempt", "{\"press\":1}", 200));
        assertThat(p.get("entered").size()).isZero();
        assertThat(p.get("attempts").asInt()).isEqualTo(1);
        post(id, "/attempt", "{\"press\":3}", 409);
        for (int step : new int[] {2, 0}) {
            post(id, "/attempt", "{\"press\":" + step + "}", 200);
        }
        assertThat(puzzle(post(id, "/attempt", "{\"press\":2}", 200)).get("status").asText()).isEqualTo("SOLVED");
    }

    @Test
    void lightsAlwaysHaveASolution() throws Exception {
        String id = create("{\"title\":\"Painel\",\"kind\":\"LUZES\",\"size\":3}");
        List<Integer> lit = new ArrayList<>();
        puzzle(call(HttpMethod.GET, scene, 200, "")).get("entered").forEach(n -> lit.add(n.asInt()));
        assertThat(lit.size()).isLessThan(9);
        int solution = IntStream.range(1, 512).filter(mask -> {
            List<Integer> now = lit;
            for (int i = 0; i < 9; i++) {
                now = (mask >> i & 1) == 1 ? Puzzle.toggled(3, now, i) : now;
            }
            return now.size() == 9;
        }).findFirst().orElseThrow();
        JsonNode last = null;
        for (int i = 0; i < 9; i++) {
            last = (solution >> i & 1) == 1 ? post(id, "/attempt", "{\"press\":" + i + "}", 200) : last;
        }
        assertThat(puzzle(last).get("status").asText()).isEqualTo("SOLVED");
    }

    @Test
    void impossiblePuzzlesAreRefused() throws Exception {
        assertThat(call(HttpMethod.POST, scene + "/puzzles", 409, "{\"title\":\"X\",\"kind\":\"ENIGMA\",\"answers\":[\"!\"]}").get("detail").asText())
                .contains("resposta aceita");
        assertThat(call(HttpMethod.POST, scene + "/puzzles", 409, "{\"title\":\"X\",\"kind\":\"SEQUENCIA\",\"options\":[\"a\",\"b\"],\"order\":[0,5]}")
                .get("detail").asText()).contains("não existe");
        String id = create("{\"title\":\"Cofre\",\"kind\":\"COMBINACAO\",\"answers\":[\"4031\"]}");
        call(HttpMethod.PUT, scene + "/puzzles/" + id + "/shown", 200, "{\"shown\":true}");
        assertThat(display().at("/puzzle/length").asInt()).isEqualTo(4);
        assertThat(puzzle(post(id, "/attempt", "{\"text\":\"4031\"}", 200)).get("status").asText()).isEqualTo("SOLVED");
    }

    @Test
    void masterDirectsThePlayersCamera() throws Exception {
        assertThat(display().at("/view/mode").asText()).isEqualTo("AUTO");
        call(HttpMethod.PUT, scene + "/player-view", 200, "{\"mode\":\"FIXED\",\"x\":4,\"y\":5,\"distance\":12,\"azimuth\":1.2,\"tilt\":0.8}");
        assertThat(display().at("/view/azimuth").asDouble()).isEqualTo(1.2);
        call(HttpMethod.PUT, scene + "/handout", 200, "{\"title\":\"Carta selada\",\"text\":\"Venha só.\"}");
        assertThat(display().at("/handout/title").asText()).isEqualTo("Carta selada");
        call(HttpMethod.DELETE, scene + "/handout", 200, "");
        assertThat(display().get("handout").isNull()).isTrue();
    }

    private String create(String body) throws Exception {
        return call(HttpMethod.POST, scene + "/puzzles", 201, body).at("/scene/puzzles/0/id").asText();
    }

    private static JsonNode puzzle(JsonNode board) {
        return board.at("/scene/puzzles/0");
    }

    private JsonNode post(String id, String path, String body, int status) throws Exception {
        return call(HttpMethod.POST, scene + "/puzzles/" + id + path, status, body);
    }

    private JsonNode display() throws Exception {
        return call(HttpMethod.GET, scene + "/display", 200, "");
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = mvc.perform(request(method, url)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }
}
