package com.tebm.v3.compendium;

import com.tebm.v3.item.Item;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Defenses;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada leitor de livro contra o almanaque de teste, que é pequeno o bastante para conferir inteiro. */
class TestAlmanacTests {

    private static final Compendium BOOKS = new Compendium(Path.of("src/test/resources/livros-de-teste"));

    @Test
    void readsEverySpell() {
        assertThat(BOOKS.isIncomplete()).isFalse();
        assertThat(BOOKS.spells()).hasSize(12).allSatisfy(s -> {
            assertThat(s.castingTime()).isNotBlank();
            assertThat(s.range()).isNotBlank();
            assertThat(s.duration()).isNotBlank();
            assertThat(s.classes()).as(s.name()).isNotEmpty();
            assertThat(s.page()).isEqualTo(221);
        });
        Spell fire = BOOKS.spell("bola-de-fogo");
        assertThat(fire.level()).isEqualTo(3);
        assertThat(fire.rangeM()).isEqualTo(45);
        assertThat(fire.components()).endsWith("embrulhada em papel)"); // campo em duas linhas
        assertThat(fire.shape()).isEqualTo(Spell.Shape.SPHERE);
        assertThat(fire.sizeM()).isEqualTo(6);
        assertThat(fire.saveAbility()).isEqualTo("DES");
        assertThat(fire.halfOnSave()).isTrue();
        assertThat(fire.dice()).isEqualTo("8d6");
        assertThat(fire.damageType()).isEqualTo("fogo");
        assertThat(fire.scalingDice()).isEqualTo("1d6");
        assertThat(fire.classes()).containsExactly("Feiticeiro", "Mago");
        Spell cure = BOOKS.spell("curar-ferimentos");
        assertThat(cure.healing()).isTrue();
        assertThat(cure.addsAbilityModifier()).isTrue();
        assertThat(BOOKS.spell("raio-de-fogo").attackRoll()).isTrue();
        assertThat(BOOKS.spell("raio-de-fogo").level()).isZero();
        assertThat(BOOKS.spell("onda-trovejante").shape()).isEqualTo(Spell.Shape.CUBE);
        assertThat(BOOKS.spell("onda-trovejante").sizeM()).isEqualTo(4.5);
        assertThat(BOOKS.spell("voo").duration()).isEqualTo("Concentração, até 10 minutos");
        assertThat(BOOKS.spells()).filteredOn(Spell::concentration).extracting(Spell::id).containsExactly("bencao", "voo");
    }

    @Test
    void readsWeaponsAndGear() {
        assertThat(BOOKS.weapons()).hasSize(10);
        assertThat(BOOKS.findWeapon("adaga").finesse()).isTrue();
        assertThat(BOOKS.findWeapon("adaga").longRangeM()).isEqualTo(18);
        assertThat(BOOKS.findWeapon("espada-longa").versatileDice()).isEqualTo("1d10");
        assertThat(BOOKS.findWeapon("glaive").reachM()).isEqualTo(3);
        assertThat(BOOKS.findWeapon("arco-longo").reachM()).isNull();
        assertThat(BOOKS.findWeapon("arco-longo").twoHanded()).isTrue(); // propriedade que continua na outra linha
        assertThat(BOOKS.findItem("item-cota-de-malha").weightKg()).isEqualTo(27.5);
        assertThat(BOOKS.findItem("item-pe-de-cabra").description()).startsWith("Serve de alavanca").doesNotContain("Ilumina");
    }

    @Test
    void onlyUnconditionalBonusesBecomeNumbers() {
        Item ring = BOOKS.findItem("item-anel-de-protecao");
        assertThat(ring.armorClassBonus()).isEqualTo(1);
        assertThat(ring.saveBonus()).isEqualTo(1);
        assertThat(ring.attunement()).isTrue();
        assertThat(BOOKS.findItem("item-braceletes-de-defesa").armorClassBonus()).isZero();
        assertThat(BOOKS.findItem("item-pedra-da-boa-sorte").saveBonus()).isEqualTo(1);
        assertThat(BOOKS.findItem("item-amuleto-de-saude").minimumAbilities()).isEqualTo(Map.of("CON", 19));
        assertThat(BOOKS.findItem("item-pocao-de-cura").healDice()).isEqualTo("2d4");
        assertThat(BOOKS.findItem("item-pocao-de-cura-maior").healDice()).isEqualTo("4d4");
    }

    @Test
    void readsStatBlocks() {
        assertThat(BOOKS.monsters()).extracting(Monster::id).containsExactly("carnical", "cavaleiro", "djinni", "dragao-vermelho-adulto",
                "esqueleto", "goblin", "lich", "orc");
        Monster goblin = BOOKS.findMonsterByName("Goblin 2");
        assertThat(goblin.armorClass()).isEqualTo(15);
        assertThat(goblin.hitPoints()).isEqualTo(7);
        assertThat(goblin.experience()).isEqualTo(50);
        assertThat(goblin.attacks()).containsExactly(
                new Attack("Cimitarra", 1.5, null, null, 4, "1d6", 2, "cortante"),
                new Attack("Arco Curto", null, 24.0, 96.0, 4, "1d6", 2, "perfurante"));
        Monster dragon = BOOKS.findMonster("dragao-vermelho-adulto");
        assertThat(dragon.proficiencyBonus()).isEqualTo(6);
        assertThat(dragon.saves()).containsEntry("CON", 13);
        assertThat(dragon.attacks().getFirst().dice()).isEqualTo("2d10 + 2d6");
        assertThat(BOOKS.findMonster("orc").defenses()).isEqualTo(Defenses.NONE);
        assertThat(BOOKS.findMonster("esqueleto").defenses().vulnerable()).containsExactly("concussão");
        assertThat(BOOKS.findMonster("esqueleto").defenses().conditions()).containsExactlyInAnyOrder("ENVENENADO", Defenses.EXHAUSTION);
        assertThat(BOOKS.findMonster("lich").defenses().onlyNonMagical()).isTrue();
    }

    @Test
    void readsPowersAndSpellcasting() {
        Power breath = power("dragao-vermelho-adulto", "Sopro Flamejante");
        assertThat(breath.dice()).isEqualTo("18d6");
        assertThat(breath.saveDc()).isEqualTo(21);
        assertThat(breath.halfOnSave()).isTrue();
        assertThat(breath.pool().recovery()).isEqualTo(Pool.Rest.RECHARGE);
        Power wings = power("dragao-vermelho-adulto", "Ataque com Asas");
        assertThat(wings.cost()).isEqualTo(2);
        assertThat(wings.pool().max()).isEqualTo(3);
        assertThat(power("carnical", "Efeito de Garras").condition()).isEqualTo(Condition.PARALISADO);
        Monster lich = BOOKS.findMonster("lich");
        assertThat(lich.casting().slots()).containsExactly(4, 3, 3, 3, 3, 1, 1, 1, 1);
        assertThat(lich.casting().ability()).isEqualTo("INT");
        assertThat(lich.spells()).containsExactlyInAnyOrder("raio-de-gelo", "misseis-magicos", "onda-trovejante", "bola-de-fogo", "dedo-da-morte",
                "desejo");
    }

    @Test
    void splitsTheBookAndTheSupplement() {
        assertThat(BOOKS.sections()).anySatisfy(s -> {
            assertThat(s.title()).isEqualTo("Cobertura");
            assertThat(s.page()).isEqualTo(196);
            assertThat(s.chapter()).isEqualTo("Capítulo 9: Combate");
        });
        assertThat(BOOKS.divineTalents()).hasSize(3);
        assertThat(BOOKS.findDivineTalent("ataque-aniquilador").minRank()).isEqualTo(10);
        assertThat(BOOKS.divine()).extracting(Section::title).contains("Aura Divina", "Poderio Divino");
    }

    private static Power power(String monster, String name) {
        return BOOKS.findMonster(monster).powers().stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
    }
}
