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
        "spring.datasource.url=jdbc:h2:mem:mastercharacterdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "tebm.assets-dir=target/test-assets"
})
class MasterRulesTests {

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
    void rageAddsDamageHalvesBladesAndForbidsSpells() throws Exception {
        String brute = place(create("Grom", "BARBARO", 5, STRONG + ",\"weapons\":[\"machado-grande\"]"), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 60);
        start(brute, 20, orc, 1);
        assertThat(preview(brute, orc, "Machado Grande").get("damageBonus").asInt()).isEqualTo(4);
        power(brute, "furia", "", 200);
        JsonNode preview = preview(brute, orc, "Machado Grande");
        assertThat(preview.get("damageBonus").asInt()).isEqualTo(6);
        assertThat(preview.get("notes").toString()).contains("Fúria: +2 no dano");
        assertThat(blockedPower(brute, "furia")).contains("ação bônus");
        JsonNode board = damage(brute, 11, "cortante");
        assertThat(token(board, brute).get("hitPoints").asInt()).isEqualTo(25);
        assertThat(token(damage(brute, 10, "fogo"), brute).get("hitPoints").asInt()).isEqualTo(15);
        // Descuidado: vantagem para os dois lados
        power(brute, "descuidado", "", 200);
        assertThat(preview(brute, orc, "Machado Grande").get("mode").asText()).isEqualTo("ADVANTAGE");
        assertThat(preview(orc, brute, "Ataque desarmado").get("mode").asText()).isEqualTo("ADVANTAGE");
        // A fúria dura rodadas; o Ataque Descuidado, só até o próximo turno
        call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
        board = call(HttpMethod.POST, scene + "/combat/next-turn", 200, "");
        assertThat(token(board, brute).get("effects")).hasSize(1);
        assertThat(token(board, brute).at("/effects/0/rounds").asInt()).isEqualTo(9);
        String effect = token(board, brute).at("/effects/0/id").asText();
        call(HttpMethod.DELETE, scene + "/tokens/" + brute + "/effects/" + effect, 200, "");
        assertThat(preview(brute, orc, "Machado Grande").get("damageBonus").asInt()).isEqualTo(4);
        assertThat(token(call(HttpMethod.POST, scene + "/undo", 200, ""), brute).get("effects")).hasSize(1);
    }

    @Test
    void sneakAttackIsPartOfTheDamageOncePerTurn() throws Exception {
        String rogue = place(create("Nix", "LADINO", 5, "\"weapons\":[\"rapieira\"]"), 0.75, 0.75);
        place(create("Bran", "GUERREIRO", 5, ""), 3.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 80);
        start(rogue, 20, orc, 1);
        JsonNode roll = attack(rogue, orc, "Rapieira", 15, null, "{}", 200).get("roll");
        assertThat(roll.at("/parts/1/id").asText()).isEqualTo("furtivo");
        assertThat(roll.at("/parts/1/dice").asText()).isEqualTo("3d6");
        assertThat(attack(rogue, orc, "Rapieira", 20, null, "{}", 200).at("/roll/parts/1/dice").asText()).isEqualTo("6d6");
        JsonNode done = attack(rogue, orc, "Rapieira", 15, 4, "{\"furtivo\":10}", 200);
        assertThat(done.get("damage").asInt()).isEqualTo(17); // 4 + DES 3 + 10
        action(rogue, "EXTRA_ACTION", 200);
        assertThat(attack(rogue, orc, "Rapieira", 15, null, "{}", 200).at("/roll/parts")).hasSize(1);
    }

    @Test
    void defensesSplitMixedDamageAndTheMasterCanOverride() throws Exception {
        String sword = call(HttpMethod.POST, campaign + "/homebrew/weapons", 201, """
                {"name":"Espada em Chamas","martial":true,"dice":"1d8","damageType":"cortante","extraDice":"1d6",
                 "extraDamageType":"fogo","classes":[]}""").get("id").asText();
        String hero = place(create("Bran", "GUERREIRO", 5, "\"weapons\":[\"%s\",\"espada-longa\"]".formatted(sword)), 0.75, 0.75);
        String imp = enemy("Diabrete", 2.25, 0, 100, ",\"defenses\":{\"resist\":[\"cortante\"],\"immune\":[\"fogo\"],"
                + "\"vulnerable\":[\"frio\"],\"onlyNonMagical\":true,\"conditions\":[\"ENVENENADO\"]}");
        JsonNode parts = attack(hero, imp, "Espada em Chamas", 15, null, "{}", 200).at("/roll/parts");
        assertThat(parts).hasSize(2);
        assertThat(parts.at("/0/factor").asDouble()).isEqualTo(1); // arma mágica ignora a resistência
        assertThat(parts.at("/1/factor").asDouble()).isZero();
        assertThat(attack(hero, imp, "Espada em Chamas", 15, 6, "{\"ataque-1\":5}", 200).get("damage").asInt()).isEqualTo(6);
        assertThat(attack(hero, imp, "Espada Longa", 15, 7, "{}", 200).get("damage").asInt()).isEqualTo(3);
        assertThat(attack(hero, imp, "Espada Longa", 15, 7, "{},\"forceFactor\":2", 200).get("damage").asInt()).isEqualTo(14);
        assertThat(token(damage(imp, 5, "frio"), imp).get("hitPoints").asInt()).isEqualTo(100 - 6 - 3 - 14 - 10);
        assertThat(token(damage(imp, 5, null), imp).get("hitPoints").asInt()).isEqualTo(62);
        assertThat(call(HttpMethod.PUT, scene + "/tokens/" + imp + "/conditions", 409, "{\"conditions\":[\"ENVENENADO\"]}")
                .get("detail").asText()).contains("imune a envenenado");
    }

    @Test
    void exhaustionWeighsLevelByLevelAndRestRemovesOne() throws Exception {
        String hero = place(create("Bran", "GUERREIRO", 5, ""), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 60);
        assertThat(token(exhaust(hero, 2), hero).get("speedM").asDouble()).isEqualTo(4.5);
        exhaust(hero, 3);
        assertThat(preview(hero, orc, "Ataque desarmado").get("notes").toString()).contains("atacante exausto");
        JsonNode board = exhaust(hero, 4);
        assertThat(token(board, hero).get("maxHitPoints").asInt()).isEqualTo(15);
        assertThat(token(board, hero).get("hitPoints").asInt()).isEqualTo(15);
        board = call(HttpMethod.POST, scene + "/tokens/" + hero + "/turn-action", 200, "{\"action\":\"LONG_REST\"}");
        assertThat(token(board, hero).get("exhaustion").asInt()).isEqualTo(3);
        assertThat(token(board, hero).get("hitPoints").asInt()).isEqualTo(30);
        assertThat(token(exhaust(hero, 6), hero).get("dead").asBoolean()).isTrue();
        assertThat(token(call(HttpMethod.POST, scene + "/undo", 200, ""), hero).get("dead").asBoolean()).isFalse();
    }

    @Test
    void poolsAreSharedSpentAndRecoveredByTheRightRest() throws Exception {
        String fighter = place(create("Bran", "GUERREIRO", 5, "\"weapons\":[\"espada-longa\"],\"subclass\":\"Mestre de Batalha\""), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 90);
        start(fighter, 20, orc, 1);
        damage(fighter, 20, null);
        assertThat(power(fighter, "folego", "", 409).get("detail").asText()).contains("1d10");
        assertThat(token(power(fighter, "folego", ",\"amount\":6", 200), fighter).get("hitPoints").asInt()).isEqualTo(21);
        assertThat(blockedPower(fighter, "folego")).contains("descanso curto");
        hit(fighter, orc, "Espada Longa", 200);
        attack(fighter, orc, "Espada Longa", 15, 3, "{\"manobra\":5}", 200);
        assertThat(powerOption(fighter, "manobra").get("used").asInt()).isEqualTo(1);
        assertThat(blocked(fighter, "Espada Longa")).isNotNull();
        power(fighter, "surto", "", 200);
        assertThat(blocked(fighter, "Espada Longa")).isNull();
        call(HttpMethod.POST, scene + "/combat/end", 200, "");
        action(fighter, "SHORT_REST", 200);
        assertThat(blockedPower(fighter, "surto")).isNull();
        assertThat(powerOption(fighter, "manobra").get("used").asInt()).isZero();
        call(HttpMethod.PUT, scene + "/tokens/" + fighter + "/resources", 200, "{\"pool\":\"surto\",\"used\":1}");
        assertThat(blockedPower(fighter, "surto")).isNotNull();
    }

    @Test
    void divinePowersHealSmiteAndTurn() throws Exception {
        String paladin = place(create("Aldo", "PALADINO", 5, "\"weapons\":[\"espada-longa\"],\"subclass\":\"Juramento de Devoção\""), 0.75, 0.75);
        String ally = place(create("Bran", "GUERREIRO", 5, ""), 0.75, 2.25);
        String zombie = enemy("Zumbi", 2.25, 0, 90);
        damage(ally, 20, null);
        String heal = ",\"targetIds\":[\"" + ally + "\"],\"amounts\":{\"" + ally + "\":%d}";
        power(paladin, "cura-maos", heal.formatted(26), 409);
        assertThat(token(power(paladin, "cura-maos", heal.formatted(12), 200), ally).get("hitPoints").asInt()).isEqualTo(22);
        assertThat(powerOption(paladin, "cura-maos").get("used").asInt()).isEqualTo(12);
        JsonNode parts = attack(paladin, zombie, "Espada Longa", 15, null, "{}", 200).at("/roll/parts");
        assertThat(parts.toString()).contains("destruicao-1").contains("destruicao-2").contains("3d8");
        JsonNode board = attack(paladin, zombie, "Espada Longa", 15, 5, "{\"destruicao-2\":14}", 200).get("board");
        assertThat(token(board, zombie).get("hitPoints").asInt()).isEqualTo(71);
        assertThat(token(board, paladin).at("/slots/1/used").asInt()).isEqualTo(1);
        // CD 8 + 3 + CAR 0 = 11
        String turn = ",\"targetIds\":[\"%s\"],\"saves\":{\"%s\":%d}".formatted(zombie, zombie, 5);
        assertThat(token(power(paladin, "expulsar-profano", turn, 200), zombie).get("conditions").toString()).contains("AMEDRONTADO");
        assertThat(blockedPower(paladin, "arma-sagrada")).contains("Canalizar Divindade");
    }

    @Test
    void multiclassCombinesHitDiceSlotsAndProficiencies() throws Exception {
        String extra = "\"otherClasses\":[{\"characterClass\":\"MAGO\",\"level\":3}],\"spells\":[\"bola-de-fogo\"]";
        assertThat(refused("CLERIGO", extra)).contains("Bola de Fogo é de 3º nível; Mago de nível 3 chega ao 2º");
        JsonNode mixed = character(create("Olive", "CLERIGO", 5,
                "\"otherClasses\":[{\"characterClass\":\"MAGO\",\"level\":3}],\"spells\":[\"misseis-magicos\",\"bencao\"]"));
        assertThat(mixed.at("/derived/hitDice").asText()).isEqualTo("2d8 + 3d6");
        assertThat(mixed.at("/derived/slots/2/max").asInt()).isEqualTo(2); // conjurador de 5º nível: 4/3/2
        assertThat(refused("BARBARO", "\"otherClasses\":[{\"characterClass\":\"MAGO\",\"level\":1}]")).contains("Bárbaro exige 13 em FOR");
        assertThat(refused("MAGO", "\"otherClasses\":[{\"characterClass\":\"LADINO\",\"level\":5}]")).contains("passam do nível");

        String id = create("Nix", "LADINO", 2, "");
        call(HttpMethod.POST, "/api/v1/characters/" + id + "/experience", 200, "{\"amount\":900}");
        JsonNode next = call(HttpMethod.GET, "/api/v1/characters/" + id + "/level-up?characterClass=MAGO", 200, "");
        assertThat(next.get("hitDie").asInt()).isEqualTo(6);
        assertThat(next.get("classLevel").asInt()).isEqualTo(1);
        call(HttpMethod.POST, "/api/v1/characters/" + id + "/level-up", 409, "{\"characterClass\":\"BARDO\"}");
        JsonNode grown = call(HttpMethod.POST, "/api/v1/characters/" + id + "/level-up", 200, "{\"characterClass\":\"MAGO\",\"hitDie\":4}");
        assertThat(grown.at("/derived/hitDice").asText()).isEqualTo("2d8 + 1d6");
        assertThat(grown.at("/derived/slots/0/max").asInt()).isEqualTo(2);
        assertThat(grown.at("/sheet/maxHitPoints").asInt()).isEqualTo(35);
    }

    @Test
    void featuresAndNumbersFollowTheSubclass() throws Exception {
        String champion = create("Bran", "GUERREIRO", 7, "\"subclass\":\"Campeão\",\"weapons\":[\"espada-longa\"]");
        String features = call(HttpMethod.GET, "/api/v1/characters/" + champion + "/features", 200, "").toString();
        assertThat(features).contains("Crítico Aprimorado").contains("Surto de Ação").doesNotContain("Superioridade em Combate");
        String token = place(champion, 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 90);
        assertThat(attack(token, orc, "Espada Longa", 19, null, "{}", 200).at("/roll/critical").asBoolean()).isTrue();
        assertThat(character(create("Eld", "GUERREIRO", 7, "\"subclass\":\"Cavaleiro Arcano\",\"spells\":[\"escudo-arcano\"]"))
                .at("/derived/slots/1/max").asInt()).isEqualTo(2);
        create("Vida", "CLERIGO", 1, "\"subclass\":\"Domínio da Vida\",\"armor\":\"PLACAS\"");
    }

    @Test
    void awardedExperienceCanBeTakenBack() throws Exception {
        String a = create("Kael", "MONGE", 1, "");
        place(a, 0.75, 0.75);
        String ogre = enemy("Ogro", 9.75, 450, 20);
        damage(ogre, 20, null);
        call(HttpMethod.POST, scene + "/experience", 200,
                "{\"total\":450,\"characterIds\":[\"%s\"],\"foeIds\":[\"%s\"]}".formatted(a, ogre));
        assertThat(call(HttpMethod.GET, scene + "/experience", 200, "").get("lastAward").asText()).isEqualTo("Kael: 450 XP");
        call(HttpMethod.DELETE, scene + "/experience", 200, "");
        assertThat(character(a).get("experience").asInt()).isZero();
        assertThat(call(HttpMethod.GET, scene + "/experience", 200, "").get("total").asInt()).isEqualTo(450);
        call(HttpMethod.DELETE, scene + "/experience", 409, "");
    }

    @Test
    void theMasterForgesPowersAndAppliesEffectsByHand() throws Exception {
        String forged = call(HttpMethod.POST, campaign + "/homebrew/powers", 201, """
                {"name":"Grito Rubro","economy":"ACTION","uses":1,"recovery":"LONG","targets":"MANY","rangeM":9,"amount":"DAMAGE",
                 "dice":"2d6","bonus":2,"damageType":"psíquico","saveAbility":"SAB","saveDcAbility":"CON","halfOnSave":true,
                 "condition":"AMEDRONTADO","effect":{"name":"Marcado","rounds":2,"attackedBy":"ADVANTAGE"},"classes":[],"minLevel":3}
                """).get("id").asText();
        String hero = place(create("Bran", "GUERREIRO", 5, "\"powers\":[\"" + forged + "\"]"), 0.75, 0.75);
        String orc = enemy("Orc", 2.25, 0, 40);
        String far = enemy("Longe", 20.25, 0, 40);
        String use = ",\"amount\":7,\"targetIds\":[\"%s\"],\"saves\":{\"%s\":4}";
        assertThat(power(hero, forged, use.formatted(far, far), 409).get("detail").asText()).contains("fora de alcance");
        JsonNode board = power(hero, forged, use.formatted(orc, orc), 200);
        assertThat(token(board, orc).get("hitPoints").asInt()).isEqualTo(31);
        assertThat(token(board, orc).get("conditions").toString()).contains("AMEDRONTADO");
        assertThat(preview(hero, orc, "Ataque desarmado").get("notes").toString()).contains("alvo sob Marcado");
        assertThat(blockedPower(hero, forged)).contains("descanso longo");
        board = call(HttpMethod.POST, scene + "/tokens/" + orc + "/effects", 200,
                "{\"name\":\"Escudo da Fé\",\"armorBonus\":2,\"saveBonus\":1}");
        assertThat(token(board, orc).get("currentArmorClass").asInt()).isEqualTo(15);
        assertThat(token(board, orc).get("armorClass").asInt()).isEqualTo(13);
    }

    @Test
    void wallsAndDoorsStopStepsAndSight() throws Exception {
        String hero = place(create("Bran", "GUERREIRO", 5, "\"weapons\":[\"arco-longo\"]"), 0.75, 0.75);
        String orc = enemy("Orc", 6.75, 0, 40);
        // Coluna 2 inteira (linhas 0 a 13)
        String cells = java.util.stream.IntStream.range(0, 14).mapToObj(r -> String.valueOf(r * 20 + 2))
                .collect(java.util.stream.Collectors.joining(","));
        JsonNode board = call(HttpMethod.POST, scene + "/cells", 200, "{\"layer\":\"WALL\",\"on\":true,\"cells\":[" + cells + "]}");
        assertThat(board.at("/scene/walls").asText()).isNotEmpty();
        assertThat(preview(hero, orc, "Arco Longo").get("reason").asText()).contains("parede");
        String to = "{\"x\":5.25,\"y\":0.75,\"mode\":\"PLAY\"}";
        assertThat(call(HttpMethod.POST, scene + "/tokens/" + hero + "/position/preview", 200, to).get("allowed").asBoolean()).isFalse();
        String door = "{\"type\":\"PORTA\",\"x\":3.75,\"y\":0.75,\"angle\":0,\"open\":%s}";
        board = call(HttpMethod.POST, scene + "/props", 201, door.formatted(false));
        assertThat(preview(hero, orc, "Arco Longo").get("allowed").asBoolean()).isFalse();
        call(HttpMethod.PUT, scene + "/props/" + board.at("/scene/props/0/id").asText(), 200, door.formatted(true));
        assertThat(preview(hero, orc, "Arco Longo").get("allowed").asBoolean()).isTrue();
        assertThat(call(HttpMethod.POST, scene + "/tokens/" + hero + "/position/preview", 200, to).get("costM").asDouble()).isEqualTo(4.5);
        // Pela névoa, a tela dos jogadores não entrega as paredes
        call(HttpMethod.PUT, scene + "/fog", 200, "{\"enabled\":true}");
        call(HttpMethod.POST, scene + "/present", 200, "");
        JsonNode display = call(HttpMethod.GET, "/api/v1/display", 200, "");
        assertThat(display.get("walls").asText()).isEmpty();
        assertThat(display.get("props")).isEmpty();
        call(HttpMethod.POST, scene + "/undo", 200, "");
        assertThat(call(HttpMethod.POST, scene + "/undo", 200, "").at("/scene/props/0/open").asBoolean()).isFalse();
    }

    private static final String STRONG = "\"abilities\":{\"strength\":18,\"dexterity\":14,\"constitution\":14,\"intelligence\":8,"
            + "\"wisdom\":10,\"charisma\":10}";

    private JsonNode preview(String attacker, String target, String name) throws Exception {
        return call(HttpMethod.POST, scene + "/attack", 200, "{\"attackerId\":\"%s\",\"targetId\":\"%s\",\"attack\":%d,\"cover\":\"NONE\"}"
                .formatted(attacker, target, indexOf(attacker, name))).get("preview");
    }

    /** extra é o JSON de extraDamage, podendo continuar com outros campos do pedido. */
    private JsonNode attack(String attacker, String target, String name, int d20, Integer dice, String extra, int status) throws Exception {
        return call(HttpMethod.POST, scene + "/attack", status,
                "{\"attackerId\":\"%s\",\"targetId\":\"%s\",\"attack\":%d,\"cover\":\"NONE\",\"d20\":[%d],\"damageDice\":%s,\"extraDamage\":%s}"
                        .formatted(attacker, target, indexOf(attacker, name), d20, dice, extra));
    }

    private JsonNode damage(String token, int amount, String type) throws Exception {
        return call(HttpMethod.POST, scene + "/tokens/" + token + "/hit-points", 200,
                "{\"delta\":-" + amount + (type == null ? "" : ",\"damageType\":\"" + type + "\"") + "}");
    }

    private JsonNode exhaust(String token, int level) throws Exception {
        return call(HttpMethod.PUT, scene + "/tokens/" + token + "/exhaustion", 200, "{\"level\":" + level + "}");
    }

    private JsonNode power(String token, String id, String extra, int status) throws Exception {
        return call(HttpMethod.POST, scene + "/tokens/" + token + "/powers", status, "{\"powerId\":\"" + id + "\"" + extra + "}");
    }

    private JsonNode powerOption(String token, String id) throws Exception {
        for (JsonNode p : actions(token).get("powers")) {
            if (p.at("/power/id").asText().equals(id)) {
                return p;
            }
        }
        throw new AssertionError("poder ausente: " + id);
    }

    private String blockedPower(String token, String id) throws Exception {
        return powerOption(token, id).get("blocked").textValue();
    }

    private String enemy(String name, double x, int xp, int hp, String more) throws Exception {
        JsonNode tokens = call(HttpMethod.POST, scene + "/tokens", 201, """
                {"x":%s,"y":0.75,"sheet":{"name":"%s","kind":"ENEMY","size":"MEDIUM","icon":"axe","maxHitPoints":%d,"armorClass":13,
                 "speedM":9,"experiencePoints":%d,"abilities":{"strength":10,"dexterity":10,"constitution":10,"intelligence":10,
                 "wisdom":10,"charisma":10}%s}}""".formatted(x, name, hp, xp, more)).get("tokens");
        return tokens.get(tokens.size() - 1).get("id").asText();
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
