package com.tebm.v3.integrity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tebm.v3.character.CharacterRepository;
import com.tebm.v3.character.PlayerCharacter;
import com.tebm.v3.item.Coins;
import com.tebm.v3.item.InventoryEntry;
import com.tebm.v3.power.Pool;
import com.tebm.v3.token.Token;
import com.tebm.v3.token.TokenRepository;
import com.tebm.v3.token.TokenState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Nada some, nada se duplica e desfazer devolve só o que a ação mudou. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:integritydb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class IntegrityTests {

    private static final String POTION = "item-pocao-de-cura";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private CharacterRepository characters;
    @Autowired
    private TokenRepository tokens;
    @Autowired
    private PlatformTransactionManager transactions;

    private String campaign;
    private String scene;
    private String ana;
    private String bia;

    @BeforeEach
    void setUp() throws Exception {
        campaign = newCampaign();
        scene = "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Cripta\",\"terrain\":\"STONE\",\"widthM\":30,\"heightM\":21,\"gridEnabled\":true}").get("id").asText();
        ana = create(campaign, "Ana");
        bia = create(campaign, "Bia");
    }

    // ── Mochila ──────────────────────────────────────────────

    @Test
    void aFullPileOverflowsIntoAnother() throws Exception {
        carry(ana, 10);
        carry(bia, 9995);
        give(ana, bia, 10, 200);
        assertThat(piles(ana)).isEmpty();
        assertThat(piles(bia)).containsExactly(9999, 6);

        // Com uma pilha cheia, o próximo vai para a que ainda tem lugar
        add(bia, 3, 200);
        assertThat(piles(bia)).containsExactly(9999, 9);
        add(bia, 1, 200);
        assertThat(piles(bia)).containsExactly(9999, 10);
    }

    @Test
    void partialGiftsKeepTheTotalAndInvalidOnesChangeNothing() throws Exception {
        carry(ana, 10);
        give(ana, bia, 4, 200);
        assertThat(piles(ana)).containsExactly(6);
        assertThat(piles(bia)).containsExactly(4);
        give(ana, bia, 7, 409);
        give(ana, bia, 0, 400);
        give(ana, bia, -3, 400);
        give(ana, ana, 1, 409);
        give(ana, create(newCampaign(), "Estranho"), 1, 409);
        give(ana, UUID.randomUUID().toString(), 1, 404);
        assertThat(piles(ana)).containsExactly(6);
        assertThat(piles(bia)).containsExactly(4);
    }

    @Test
    void aFullBagRefusesTheWholeGift() throws Exception {
        carry(ana, 10);
        carry(bia, 9995);
        // 199 itens distintos por anotação, mais a poção: os 200 lugares ocupados
        fill(bia, 199);
        give(ana, bia, 10, 409);
        assertThat(total(ana)).isEqualTo(10);
        assertThat(total(bia)).isEqualTo(9995 + 199);
        give(ana, bia, 4, 200); // cabe na pilha que já existe
        assertThat(total(ana) + total(bia)).isEqualTo(10 + 9995 + 199);
    }

    @Test
    void twoGiftsOfTheSameItemAtOnceNeverDuplicateIt() throws Exception {
        String caio = create(campaign, "Caio");
        for (int round = 0; round < 8; round++) {
            carry(ana, 5);
            int before = total(ana) + total(bia) + total(caio);
            String key = key(ana);
            List<Integer> answers = together(() -> give(ana, key, bia, 5), () -> give(ana, key, caio, 5));
            assertThat(answers).allMatch(s -> s == 200 || s == 404 || s == 409).containsOnlyOnce(200);
            assertThat(total(ana) + total(bia) + total(caio)).isEqualTo(before);
        }
    }

    @Test
    void aStaleSheetNeverOverwritesANewerOne() {
        TransactionTemplate outer = new TransactionTemplate(transactions);
        TransactionTemplate inner = new TransactionTemplate(transactions);
        inner.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        assertThatThrownBy(() -> outer.executeWithoutResult(a -> {
            PlayerCharacter stale = characters.require(UUID.fromString(ana));
            inner.executeWithoutResult(b -> gold(characters.require(UUID.fromString(ana)), 7));
            gold(stale, 3);
        })).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(characters.require(UUID.fromString(ana)).getSheet().coins().gold()).isEqualTo(7);
    }

    // ── Desfazer ─────────────────────────────────────────────

    @Test
    void undoingTheStartOfCombatGivesEverythingBack() throws Exception {
        String a = place(ana, 0.75, 0.75);
        String b = place(bia, 6.75, 0.75);
        start(a, 20, b, 10);
        call(HttpMethod.POST, scene + "/combat/end", 200, "");
        // Reserva que volta a cada turno, gasta entre dois combates
        for (String t : List.of(a, b)) {
            call(HttpMethod.PUT, scene + "/tokens/" + t + "/resources", 200, "{\"pool\":\"" + eachTurnPool() + "\",\"used\":2}");
        }
        JsonNode before = board();
        List<TokenState> states = states(a, b);
        assertThat(states).allMatch(s -> s.resourcesUsed().containsValue(2));
        start(b, 15, a, 5);
        JsonNode after = undo();
        for (String t : List.of(a, b)) {
            assertThat(token(after, t)).isEqualTo(token(before, t));
        }
        assertThat(states(a, b)).isEqualTo(states);
        assertThat(after.get("turnOrder")).isEqualTo(before.get("turnOrder"));
        assertThat(after.at("/scene/round").asInt()).isZero();
    }

    @Test
    void undoingAPotionKeepsWhatChangedHandsAfterwards() throws Exception {
        String a = place(ana, 0.75, 0.75);
        call(HttpMethod.POST, scene + "/tokens/" + a + "/hit-points", 200, "{\"delta\":-20,\"magical\":false}");
        carry(ana, 2);
        call(HttpMethod.POST, scene + "/tokens/" + a + "/items", 200, "{\"key\":\"" + key(ana) + "\",\"amount\":5}");
        give(ana, bia, 1, 200); // a última poção mudou de dono pela ficha
        call(HttpMethod.PUT, "/api/v1/characters/" + ana + "/coins", 200, "{\"copper\":0,\"silver\":0,\"electrum\":0,\"gold\":9,\"platinum\":0}");
        assertThat(token(undo(), a).get("hitPoints").asInt()).isEqualTo(10);
        assertThat(total(ana)).isEqualTo(1);
        assertThat(total(bia)).isEqualTo(1);
        assertThat(character(ana).at("/sheet/coins/gold").asInt()).isEqualTo(9);
    }

    @Test
    void undoingAnAttemptKeepsPuzzlesCreatedOrChangedAfterwards() throws Exception {
        String first = puzzle("Primeiro", "sombra");
        attempt(first, "o medo");
        String second = puzzle("Segundo", "lua");
        JsonNode puzzles = undo().at("/scene/puzzles");
        assertThat(puzzles.findValuesAsText("id")).containsExactly(first, second);
        assertThat(puzzles.at("/0/attempts").asInt()).isZero();

        attempt(first, "o medo");
        call(HttpMethod.PUT, scene + "/puzzles/" + first, 200, riddle("Refeito", "vento"));
        assertThat(undo().at("/scene/puzzles/0/setup/title").asText()).isEqualTo("Refeito");

        attempt(first, "o medo");
        call(HttpMethod.DELETE, scene + "/puzzles/" + first, 200, "");
        assertThat(undo().at("/scene/puzzles").findValuesAsText("id")).containsExactly(second);
    }

    @Test
    void everyTableActionComesBackWithUndo() throws Exception {
        String a = place(ana, 0.75, 0.75);
        String b = place(bia, 6.75, 0.75);
        carry(ana, 2);
        call(HttpMethod.POST, scene + "/tokens/" + a + "/hit-points", 200, "{\"delta\":-20,\"magical\":false}");
        start(a, 20, b, 10);
        String t = scene + "/tokens/" + a;
        undone(HttpMethod.PATCH, t + "/position", "{\"x\":2.25,\"y\":0.75,\"mode\":\"PLAY\"}");
        undone(HttpMethod.POST, t + "/hit-points", "{\"delta\":-3,\"magical\":false}");
        undone(HttpMethod.POST, t + "/hit-points", "{\"delta\":-10,\"magical\":false}");
        undone(HttpMethod.POST, t + "/hit-points", "{\"delta\":4,\"magical\":false}");
        undone(HttpMethod.POST, t + "/temporary-hit-points", "{\"amount\":6}");
        undone(HttpMethod.PUT, t + "/exhaustion", "{\"level\":2}");
        undone(HttpMethod.PUT, t + "/conditions", "{\"conditions\":[\"CAIDO\"]}");
        undone(HttpMethod.POST, t + "/turn-action", "{\"action\":\"DASH\"}");
        undone(HttpMethod.POST, t + "/items", "{\"key\":\"" + key(ana) + "\",\"amount\":5}");
        undone(HttpMethod.POST, scene + "/combat/next-turn", "");
        undone(HttpMethod.POST, scene + "/combat/end", "");
        undone(HttpMethod.POST, scene + "/cells", "{\"layer\":\"WALL\",\"on\":true,\"cells\":[40,41]}");
        undone(HttpMethod.POST, scene + "/cells", "{\"layer\":\"DIFFICULT\",\"on\":true,\"cells\":[42]}");
        undone(HttpMethod.PUT, scene + "/fog", "{\"enabled\":true}");
        undone(HttpMethod.POST, scene + "/props", "{\"type\":\"PORTA\",\"x\":9,\"y\":9,\"angle\":0,\"open\":false}");
    }

    /** A ação muda a mesa, e desfazer devolve cena, tokens, turnos e mochila exatamente como estavam. */
    private void undone(HttpMethod method, String url, String body) throws Exception {
        JsonNode before = board();
        JsonNode bag = character(ana).at("/sheet/inventory");
        String what = method + " " + url + " " + body;
        JsonNode changed = mvcCall(method, url, body);
        assertThat(changed.toString()).as(what).isNotEqualTo(before.toString());
        JsonNode after = undo();
        for (String part : List.of("scene", "tokens", "turnOrder", "chronicle")) {
            assertThat(after.get(part)).as(what + " → " + part).isEqualTo(before.get(part));
        }
        assertThat(character(ana).at("/sheet/inventory")).as(what).isEqualTo(bag);
    }

    // ── Atalhos ──────────────────────────────────────────────

    private static String eachTurnPool() {
        return Pool.turn("lendaria", "", 3).id();
    }

    /** Tudo o que o token guarda, inclusive o que a API não mostra. */
    private List<TokenState> states(String... ids) {
        return Stream.of(ids).map(id -> tokens.findById(UUID.fromString(id)).map(Token::state).orElseThrow()).toList();
    }

    private static void gold(PlayerCharacter c, int gold) {
        c.carry(c.getSheet().inventory(), new Coins(0, 0, 0, gold, 0));
    }

    private static List<Integer> together(Callable<Integer> one, Callable<Integer> two) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> all = List.of(one, two).stream().map(c -> pool.submit(() -> {
                go.await();
                return c.call();
            })).toList();
            go.countDown();
            return List.of(all.get(0).get(), all.get(1).get());
        }
    }

    private String newCampaign() throws Exception {
        return "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Integridade\"}").get("id").asText();
    }

    private String create(String in, String name) throws Exception {
        return call(HttpMethod.POST, in + "/characters", 201, """
                {"level":3,"experience":0,"sheet":{"name":"%s","characterClass":"GUERREIRO","icon":"sword","maxHitPoints":30,"speedM":9,
                 "abilities":{"strength":10,"dexterity":16,"constitution":12,"intelligence":16,"wisdom":14,"charisma":10}}}"""
                .formatted(name)).get("id").asText();
    }

    private String place(String id, double x, double y) throws Exception {
        JsonNode tokens = call(HttpMethod.POST, scene + "/characters", 201,
                "{\"characterId\":\"" + id + "\",\"x\":" + x + ",\"y\":" + y + "}").get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
    }

    private void start(String a, int ia, String b, int ib) throws Exception {
        call(HttpMethod.POST, scene + "/combat/start", 200, "{\"initiatives\":{\"%s\":%d,\"%s\":%d}}".formatted(a, ia, b, ib));
    }

    private String puzzle(String title, String answer) throws Exception {
        JsonNode all = mvcCall(HttpMethod.POST, scene + "/puzzles", riddle(title, answer)).at("/scene/puzzles");
        return all.get(all.size() - 1).get("id").asText();
    }

    private static String riddle(String title, String answer) {
        return "{\"title\":\"" + title + "\",\"kind\":\"ENIGMA\",\"answers\":[\"" + answer + "\"]}";
    }

    private void attempt(String puzzle, String text) throws Exception {
        call(HttpMethod.POST, scene + "/puzzles/" + puzzle + "/attempt", 200, "{\"text\":\"" + text + "\"}");
    }

    private JsonNode undo() throws Exception {
        return call(HttpMethod.POST, scene + "/undo", 200, "");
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

    private JsonNode character(String id) throws Exception {
        return call(HttpMethod.GET, "/api/v1/characters/" + id, 200, "");
    }

    /** Deixa exatamente esta quantidade na primeira pilha de poções. */
    private void carry(String who, int quantity) throws Exception {
        if (piles(who).isEmpty()) {
            add(who, 1, 200);
        }
        call(HttpMethod.PUT, "/api/v1/characters/" + who + "/inventory/" + key(who), 200,
                "{\"quantity\":" + quantity + ",\"equipped\":false,\"attuned\":false}");
    }

    private void fill(String who, int piles) {
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            PlayerCharacter c = characters.require(UUID.fromString(who));
            var bag = new ArrayList<>(c.getSheet().inventory());
            for (int i = 0; i < piles; i++) {
                bag.add(new InventoryEntry(UUID.randomUUID(), bag.getFirst().item(), 1, false, false, "frasco " + i));
            }
            c.carry(bag, c.getSheet().coins());
        });
    }

    private void add(String who, int quantity, int status) throws Exception {
        call(HttpMethod.POST, "/api/v1/characters/" + who + "/inventory", status, "{\"itemId\":\"" + POTION + "\",\"quantity\":" + quantity + "}");
    }

    private void give(String from, String to, int quantity, int status) throws Exception {
        assertThat(give(from, key(from), to, quantity)).isEqualTo(status);
    }

    private int give(String from, String key, String to, int quantity) throws Exception {
        return send(HttpMethod.POST, "/api/v1/characters/" + from + "/inventory/" + key + "/give",
                "{\"characterId\":\"" + to + "\",\"quantity\":" + quantity + "}").getStatus();
    }

    private String key(String who) throws Exception {
        return character(who).at("/sheet/inventory/0/key").asText();
    }

    private List<Integer> piles(String who) throws Exception {
        return character(who).at("/sheet/inventory").findValues("quantity").stream().map(JsonNode::asInt).toList();
    }

    private int total(String who) throws Exception {
        return piles(who).stream().mapToInt(Integer::intValue).sum();
    }

    private JsonNode mvcCall(HttpMethod method, String url, String body) throws Exception {
        MockHttpServletResponse r = send(method, url, body);
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isBetween(200, 201);
        return json.readTree(content);
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = send(method, url, body);
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }

    private MockHttpServletResponse send(HttpMethod method, String url, String body) throws Exception {
        return mvc.perform(request(method, url).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }
}
