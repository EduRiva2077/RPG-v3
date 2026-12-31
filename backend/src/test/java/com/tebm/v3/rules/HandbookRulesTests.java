package com.tebm.v3.rules;

import com.tebm.v3.NeedsBooks;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tebm.v3.TableTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Regras do Livro do Jogador (2014), com a página do PDF de onde cada uma vem. */
@TableTest
class HandbookRulesTests {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String campaign;
    private String scene;

    @BeforeEach
    void setUp() throws Exception {
        campaign = "/api/v1/campaigns/" + call(HttpMethod.POST, "/api/v1/campaigns", 201, "{\"name\":\"Regras\"}").get("id").asText();
        scene = "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Arena\",\"terrain\":\"STONE\",\"widthM\":45,\"heightM\":30,\"gridEnabled\":true}").get("id").asText();
    }

    // ── Resolução básica ─────────────────────────────────────

    /** p. 174: (valor − 10) / 2, arredondado para baixo. */
    @ParameterizedTest
    @CsvSource({"1,-5", "8,-1", "9,-1", "10,0", "11,0", "15,2", "16,3", "20,5", "30,10"})
    void abilityModifierRoundsDown(int score, int modifier) throws Exception {
        String t = token("X", "ENEMY", "MEDIUM", 0.75, score);
        assertThat(state(t).at("/abilities/0/modifier").asInt()).isEqualTo(modifier);
    }

    /** p. 194: 20 natural sempre acerta e é crítico; 1 natural sempre erra. Crítico dobra os dados, não o modificador (p. 196). */
    @Test
    @NeedsBooks
    void naturalTwentyAndOneIgnoreArmorClass() throws Exception {
        String hero = hero(0.75);
        String wall = token("Muralha", "ENEMY", "MEDIUM", 2.25, 10, 60, 40);
        String rag = token("Trapo", "ENEMY", "MEDIUM", 0.75, 10, 60, 1, 2.25);
        JsonNode roll = attack(hero, wall, 0, "NONE", "[20]").get("roll");
        assertThat(roll.get("critical").asBoolean()).isTrue();
        assertThat(roll.get("dice").asText()).isEqualTo("2d8");
        assertThat(roll.get("damageBonus").asInt()).isEqualTo(3);
        assertThat(attack(hero, rag, 0, "NONE", "[1]").at("/roll/hit").asBoolean()).isFalse();
    }

    /** p. 196: meia-cobertura +2 na CA, três-quartos +5. */
    @Test
    void coverRaisesArmorClass() throws Exception {
        String hero = hero(0.75);
        String orc = token("Orc", "ENEMY", "MEDIUM", 2.25, 10);
        assertThat(attack(hero, orc, 0, "NONE", null).at("/preview/targetArmorClass").asInt()).isEqualTo(14);
        assertThat(attack(hero, orc, 0, "HALF", null).at("/preview/targetArmorClass").asInt()).isEqualTo(16);
        assertThat(attack(hero, orc, 0, "THREE_QUARTERS", null).at("/preview/targetArmorClass").asInt()).isEqualTo(19);
    }

    /** p. 174: uma vantagem e uma desvantagem se anulam, não importa quantas de cada. */
    @Test
    void advantageAndDisadvantageCancelOut() throws Exception {
        String hero = hero(0.75);
        String orc = token("Orc", "ENEMY", "MEDIUM", 2.25, 10);
        conditions(hero, "\"CEGO\",\"ENVENENADO\"");
        assertThat(mode(hero, orc, 0)).isEqualTo("DISADVANTAGE");
        conditions(orc, "\"IMPEDIDO\"");
        assertThat(mode(hero, orc, 0)).isEqualTo("NORMAL");
    }

    // ── 0 PV e morte ─────────────────────────────────────────

    /** p. 197: o que passa de 0 mata se alcançar o máximo de PV. */
    @Test
    void massiveDamageKillsAtOnce() throws Exception {
        String a = token("Ana", "PLAYER", "MEDIUM", 0.75, 10);
        String b = token("Bia", "PLAYER", "MEDIUM", 5.25, 10);
        assertThat(state(damage(a, 39), a).get("dead").asBoolean()).isFalse();
        assertThat(state(damage(b, 40), b).get("dead").asBoolean()).isTrue();
    }

    /** p. 197: sofrer dano com 0 PV é um fracasso; os sucessos já obtidos continuam anotados. */
    @Test
    void damageAtZeroIsAFailureAndKeepsTheSuccesses() throws Exception {
        String t = fallen();
        save(t, 12);
        save(t, 10);
        JsonNode now = state(damage(t, 3), t);
        assertThat(now.get("deathFailures").asInt()).isEqualTo(1);
        assertThat(now.get("deathSuccesses").asInt()).isEqualTo(2);
        assertThat(save(t, 15).get("stable").asBoolean()).isTrue();
    }

    /** p. 197-198: estabilizar zera os dois lados; ferido de novo, ele volta aos testes com um só fracasso. */
    @Test
    void aStableCreatureStartsOverWhenHurt() throws Exception {
        String t = fallen();
        save(t, 1);
        for (int i = 0; i < 3; i++) {
            save(t, 11);
        }
        assertThat(state(t).get("stable").asBoolean()).isTrue();
        JsonNode now = state(damage(t, 1), t);
        assertThat(now.get("dead").asBoolean()).isFalse();
        assertThat(now.get("stable").asBoolean()).isFalse();
        assertThat(now.get("deathFailures").asInt()).isEqualTo(1);
        assertThat(now.get("deathSuccesses").asInt()).isZero();
    }

    /** p. 198: com 0 PV, os temporários não acordam ninguém, mas o dano vai primeiro para eles. */
    @Test
    void temporaryHitPointsStillAbsorbAtZero() throws Exception {
        String t = fallen();
        call(HttpMethod.POST, url(t) + "/temporary-hit-points", 200, "{\"amount\":5}");
        assertThat(state(t).get("hitPoints").asInt()).isZero();
        assertThat(state(damage(t, 4), t).get("deathFailures").asInt()).isZero();
        JsonNode now = state(damage(t, 4), t);
        assertThat(now.get("temporaryHitPoints").asInt()).isZero();
        assertThat(now.get("deathFailures").asInt()).isEqualTo(1);
    }

    /** p. 198: temporários não se somam, e a cura não os devolve. */
    @Test
    void temporaryHitPointsNeverAddUp() throws Exception {
        String t = token("Ana", "PLAYER", "MEDIUM", 0.75, 10);
        for (int amount : new int[] {10, 12, 7}) {
            call(HttpMethod.POST, url(t) + "/temporary-hit-points", 200, "{\"amount\":" + amount + "}");
        }
        assertThat(state(t).get("temporaryHitPoints").asInt()).isEqualTo(12);
        JsonNode now = state(damage(t, 15), t);
        assertThat(now.get("temporaryHitPoints").asInt()).isZero();
        assertThat(now.get("hitPoints").asInt()).isEqualTo(17);
    }

    /** p. 290: quem fica inconsciente cai; curado, levanta-se gastando metade do deslocamento (p. 190). */
    @Test
    void theUnconsciousFallProne() throws Exception {
        String t = fallen();
        assertThat(state(t).get("conditions").toString()).contains("CAIDO");
        call(HttpMethod.POST, url(t) + "/hit-points", 200, "{\"delta\":5,\"magical\":false}");
        assertThat(state(t).get("conditions").toString()).contains("CAIDO");
        call(HttpMethod.POST, url(t) + "/turn-action", 200, "{\"action\":\"STAND_UP\"}");
        assertThat(state(t).get("conditions")).isEmpty();
    }

    // ── Ataques contra condições ─────────────────────────────

    /** p. 289-290: contra um caído, vantagem a 1,5 m e desvantagem de longe; contra um inconsciente, de longe as duas se anulam. */
    @Test
    @NeedsBooks
    void distanceMattersAgainstTheProneAndTheUnconscious() throws Exception {
        String hero = hero(0.75);
        String far = token("Longe", "PLAYER", "MEDIUM", 15.75, 10);
        conditions(far, "\"CAIDO\"");
        assertThat(mode(hero, far, 2)).isEqualTo("DISADVANTAGE");
        conditions(far, "\"INCONSCIENTE\"");
        assertThat(mode(hero, far, 2)).isEqualTo("NORMAL");
        conditions(far, "");
        assertThat(mode(hero, far, 2)).isEqualTo("NORMAL");
        damage(far, 20);
        assertThat(mode(hero, far, 2)).isEqualTo("NORMAL");
        assertThat(attack(hero, far, 2, "NONE", null).at("/preview/notes").toString()).contains("Vantagem: alvo inconsciente", "Desvantagem: alvo caído");

        // Só agora alguém chega perto: um inimigo ao lado também daria desvantagem ao arco
        String near = token("Perto", "PLAYER", "MEDIUM", 2.25, 10);
        conditions(near, "\"CAIDO\"");
        assertThat(mode(hero, near, 0)).isEqualTo("ADVANTAGE");
        damage(near, 20);
        assertThat(mode(hero, near, 0)).isEqualTo("ADVANTAGE");
        assertThat(attack(hero, near, 0, "NONE", "[15,15]").at("/roll/critical").asBoolean()).isTrue();
    }

    /** p. 192: Esquivar vale contra quem ele vê, e se perde com deslocamento 0. */
    @Test
    void dodgingNeedsSightAndSpeed() throws Exception {
        String hero = hero(0.75);
        String orc = token("Orc", "ENEMY", "MEDIUM", 2.25, 10);
        call(HttpMethod.POST, url(orc) + "/turn-action", 200, "{\"action\":\"DODGE\"}");
        assertThat(mode(hero, orc, 0)).isEqualTo("DISADVANTAGE");
        conditions(orc, "\"AGARRADO\"");
        assertThat(mode(hero, orc, 0)).isEqualTo("NORMAL");
        conditions(orc, "\"CEGO\"");
        assertThat(mode(hero, orc, 0)).isEqualTo("ADVANTAGE");
    }

    /** p. 289-291: paralisado, atordoado, inconsciente e petrificado falham em Força e Destreza sem rolar, em magias e em poderes. */
    @ParameterizedTest
    @CsvSource({"PARALISADO", "ATORDOADO", "INCONSCIENTE", "PETRIFICADO"})
    @NeedsBooks
    void helplessCreaturesFailStrengthAndDexteritySaves(String condition) throws Exception {
        String breath = call(HttpMethod.POST, campaign + "/homebrew/powers", 201, """
                {"name":"Sopro","economy":"ACTION","uses":3,"recovery":"LONG","targets":"ONE","amount":"DAMAGE","dice":"6d6","bonus":0,"damageType":"fogo",
                 "saveAbility":"DES","saveDcAbility":"INT","halfOnSave":true,"rangeM":30,"extraAction":false,"classes":[],"minLevel":1}""").get("id").asText();
        String mage = character("Ada", "MAGO", ",\"spells\":[\"bola-de-fogo\"],\"powers\":[\"" + breath + "\"]", 0.75);
        String orc = token("Orc", "ENEMY", "MEDIUM", 15.75, 10);
        conditions(orc, "\"" + condition + "\"");
        JsonNode target = call(HttpMethod.POST, scene + "/spell/preview", 200, """
                {"casterId":"%s","spellId":"bola-de-fogo","slotLevel":3,"spendSlot":true,"x":15.75,"y":0.75}""".formatted(mage)).at("/targets/0");
        assertThat(target.get("autoFail").asBoolean()).isTrue();

        JsonNode powers = call(HttpMethod.GET, url(mage) + "/actions", 200, "").get("powers");
        String id = powers.findValuesAsText("id").stream().filter(p -> p.contains(breath)).findFirst().orElseThrow();
        String use = "{\"powerId\":\"" + id + "\",\"targetIds\":[\"" + orc + "\"],\"amount\":18}";
        assertThat(call(HttpMethod.POST, url(mage) + "/powers/preview", 200, use).at("/targets/0/autoFail").asBoolean()).isTrue();
        int expected = condition.equals("PETRIFICADO") ? 11 : 2; // petrificado resiste a todo dano
        assertThat(state(call(HttpMethod.POST, url(mage) + "/powers", 200, use), orc).get("hitPoints").asInt()).isEqualTo(expected);
    }

    // ── Concentração, resistência e exaustão ─────────────────

    /** p. 203: CD 10 ou metade do dano, o que for maior. */
    @ParameterizedTest
    @CsvSource({"1,10", "19,10", "21,10", "22,11", "35,17"})
    @NeedsBooks
    void concentrationDifficulty(int amount, int dc) throws Exception {
        String mage = character("Ada", "MAGO", ",\"spells\":[\"voo\"]", 0.75);
        call(HttpMethod.POST, scene + "/spell", 200, """
                {"casterId":"%s","spellId":"voo","slotLevel":3,"spendSlot":true,"x":0.75,"y":0.75,"targetIds":["%s"]}""".formatted(mage, mage));
        assertThat(state(damage(mage, amount), mage).get("concentrationDc").asInt()).isEqualTo(dc);
    }

    /** p. 197: resistência corta pela metade para baixo; vulnerabilidade dobra. */
    @Test
    void resistanceHalvesAndVulnerabilityDoubles() throws Exception {
        String t = place(sheet("Golem", "ENEMY", "MEDIUM", 10, 60, 14)
                .replaceFirst("\\{", "{\"defenses\":{\"resist\":[\"fogo\"],\"immune\":[\"veneno\"],\"vulnerable\":[\"frio\"],\"onlyNonMagical\":false,"
                        + "\"magicResistance\":false,\"conditions\":[]},"), 0.75, 0.75);
        assertThat(state(typed(t, 7, "fogo"), t).get("hitPoints").asInt()).isEqualTo(57);
        assertThat(state(typed(t, 9, "veneno"), t).get("hitPoints").asInt()).isEqualTo(57);
        assertThat(state(typed(t, 7, "frio"), t).get("hitPoints").asInt()).isEqualTo(43);
    }

    // ── Movimento ────────────────────────────────────────────

    /** p. 190-191: rastejar e terreno difícil custam 1 m extra por metro cada, e se somam. */
    @Test
    void crawlingAndDifficultTerrainAddUp() throws Exception {
        String t = token("Ana", "PLAYER", "MEDIUM", 0.75, 10);
        assertThat(cost(t, 5.25)).isEqualTo(4.5);
        conditions(t, "\"CAIDO\"");
        assertThat(cost(t, 5.25)).isEqualTo(9);
        call(HttpMethod.POST, scene + "/cells", 200, "{\"layer\":\"DIFFICULT\",\"on\":true,\"everything\":true,\"cells\":[]}");
        assertThat(cost(t, 5.25)).isEqualTo(13.5);
        conditions(t, "");
        assertThat(cost(t, 5.25)).isEqualTo(9);
    }

    /** p. 191: só se atravessa o espaço de um hostil duas categorias maior ou menor, como terreno difícil. */
    @ParameterizedTest
    @CsvSource({"MEDIUM,false", "LARGE,false", "HUGE,true"})
    void hostileSpaceDependsOnSize(String size, boolean passes) throws Exception {
        scene = "/api/v1/scenes/" + call(HttpMethod.POST, campaign + "/scenes", 201,
                "{\"name\":\"Corredor\",\"terrain\":\"STONE\",\"widthM\":21,\"heightM\":6,\"gridEnabled\":true}").get("id").asText();
        String hero = token("Ana", "PLAYER", "MEDIUM", 0.75, 10);
        // Quatro linhas de 14 quadrados. A última é parede; as outras, o hostil fecha sozinho ou com a ajuda de mais parede.
        call(HttpMethod.POST, scene + "/cells", 200, "{\"layer\":\"WALL\",\"on\":true,\"everything\":false,\"cells\":[42,43,44,45,46,47,48,49,50,51,52,53,54,55]}");
        if (size.equals("HUGE")) {
            token("Gigante", "ENEMY", size, 8.25, 10, 60, 14, 2.25);
        } else {
            call(HttpMethod.POST, scene + "/cells", 200, "{\"layer\":\"WALL\",\"on\":true,\"everything\":false,\"cells\":[" + (size.equals("MEDIUM") ? "19,33" : "33") + "]}");
            token("Guarda", "ENEMY", size, size.equals("MEDIUM") ? 8.25 : 7.5, 10, 60, 14, size.equals("MEDIUM") ? 0.75 : 1.5);
        }
        JsonNode move = call(HttpMethod.POST, url(hero) + "/position/preview", 200, "{\"x\":15.75,\"y\":0.75,\"mode\":\"PLAY\"}");
        assertThat(move.get("allowed").asBoolean()).as(move.toString()).isEqualTo(passes);
    }

    // ── Atalhos ──────────────────────────────────────────────

    private String fallen() throws Exception {
        String t = token("Ana", "PLAYER", "MEDIUM", 0.75, 10);
        damage(t, 20);
        return t;
    }

    private double cost(String t, double x) throws Exception {
        return call(HttpMethod.POST, url(t) + "/position/preview", 200, "{\"x\":" + x + ",\"y\":0.75,\"mode\":\"PLAY\"}").get("costM").asDouble();
    }

    private JsonNode save(String t, int d20) throws Exception {
        return state(call(HttpMethod.POST, url(t) + "/death-save", 200, "{\"d20\":" + d20 + "}"), t);
    }

    private JsonNode damage(String t, int amount) throws Exception {
        return call(HttpMethod.POST, url(t) + "/hit-points", 200, "{\"delta\":-" + amount + ",\"magical\":false}");
    }

    private JsonNode typed(String t, int amount, String type) throws Exception {
        return call(HttpMethod.POST, url(t) + "/hit-points", 200, "{\"delta\":-" + amount + ",\"damageType\":\"" + type + "\",\"magical\":false}");
    }

    private void conditions(String t, String list) throws Exception {
        call(HttpMethod.PUT, url(t) + "/conditions", 200, "{\"conditions\":[" + list + "]}");
    }

    private String mode(String attacker, String target, int attack) throws Exception {
        return attack(attacker, target, attack, "NONE", null).at("/preview/mode").asText();
    }

    private JsonNode attack(String attacker, String target, int attack, String cover, String d20) throws Exception {
        return call(HttpMethod.POST, scene + "/attack", 200, """
                {"attackerId":"%s","targetId":"%s","attack":%d,"cover":"%s"%s}""".formatted(attacker, target, attack, cover, d20 == null ? "" : ",\"d20\":" + d20));
    }

    /** FOR 16, nível 5. Ataques: 0 espada longa, 1 com duas mãos, 2 arco curto. */
    private String hero(double x) throws Exception {
        return place(sheet("Herói", "ENEMY", "MEDIUM", 16, 60, 14).replaceFirst("\\{",
                "{\"level\":5,\"characterClass\":\"GUERREIRO\",\"weapons\":[\"espada-longa\",\"arco-curto\"],"), x, 0.75);
    }

    private String character(String name, String type, String extra, double x) throws Exception {
        String id = call(HttpMethod.POST, campaign + "/characters", 201, """
                {"level":5,"experience":0,"sheet":{"name":"%s","characterClass":"%s","icon":"sword","maxHitPoints":80,"speedM":9,
                 "abilities":{"strength":10,"dexterity":10,"constitution":10,"intelligence":16,"wisdom":10,"charisma":10}%s}}"""
                .formatted(name, type, extra)).get("id").asText();
        return last(call(HttpMethod.POST, scene + "/characters", 201, "{\"characterId\":\"" + id + "\",\"x\":" + x + ",\"y\":0.75}"));
    }

    private String token(String name, String kind, String size, double x, int strength) throws Exception {
        return token(name, kind, size, x, strength, 20, 14);
    }

    private String token(String name, String kind, String size, double x, int strength, int hitPoints, int armorClass) throws Exception {
        return token(name, kind, size, x, strength, hitPoints, armorClass, 0.75);
    }

    private String token(String name, String kind, String size, double x, int strength, int hitPoints, int armorClass, double y) throws Exception {
        return place(sheet(name, kind, size, strength, hitPoints, armorClass), x, y);
    }

    private static String sheet(String name, String kind, String size, int strength, int hitPoints, int armorClass) {
        return """
                {"name":"%s","kind":"%s","size":"%s","icon":"sword","hidden":false,"maxHitPoints":%d,"armorClass":%d,"speedM":18,
                 "abilities":{"strength":%d,"dexterity":10,"constitution":10,"intelligence":10,"wisdom":10,"charisma":10}}"""
                .formatted(name, kind, size, hitPoints, armorClass, strength);
    }

    private String place(String sheet, double x, double y) throws Exception {
        return last(call(HttpMethod.POST, scene + "/tokens", 201, "{\"sheet\":" + sheet + ",\"x\":" + x + ",\"y\":" + y + "}"));
    }

    private static String last(JsonNode board) {
        return board.get("tokens").get(board.get("tokens").size() - 1).get("id").asText();
    }

    private String url(String t) {
        return scene + "/tokens/" + t;
    }

    private JsonNode state(String t) throws Exception {
        return state(call(HttpMethod.GET, scene, 200, ""), t);
    }

    private static JsonNode state(JsonNode board, String t) {
        for (JsonNode x : board.get("tokens")) {
            if (x.get("id").asText().equals(t)) {
                return x;
            }
        }
        throw new AssertionError("token ausente: " + t);
    }

    private JsonNode call(HttpMethod method, String url, int status, String body) throws Exception {
        MockHttpServletResponse r = mvc.perform(request(method, url).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        String content = r.getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getStatus()).as(method + " " + url + " " + body + " -> " + content).isEqualTo(status);
        return json.readTree(content);
    }
}
