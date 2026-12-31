package com.tebm.v3.compendium;

import com.tebm.v3.Books;
import com.tebm.v3.NeedsBooks;
import com.tebm.v3.divine.DivineTalent;
import com.tebm.v3.power.Pool;
import com.tebm.v3.power.Power;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Condition;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Confere a leitura dos livros contra valores conhecidos dos livros. */
@NeedsBooks
class CompendiumTests {

    private static final Compendium BOOKS = new Compendium(Books.FOLDER);

    @Test
    void readsGearAndMagicItems() {
        assertThat(BOOKS.items()).hasSizeGreaterThan(450);
        assertThat(BOOKS.findItem("item-cota-de-malha").weightKg()).isEqualTo(27.5);
        assertThat(BOOKS.findItem("item-corda-de-seda-15-metros").price()).isEqualTo("10 po");
        assertThat(BOOKS.findItem("item-manto-de-protecao")).satisfies(i -> {
            assertThat(i.armorClassBonus()).isEqualTo(1);
            assertThat(i.saveBonus()).isEqualTo(1);
            assertThat(i.attunement()).isTrue();
        });
        assertThat(BOOKS.findItem("item-braceletes-de-defesa").armorClassBonus()).isZero(); // tem condição: fica na descrição
        assertThat(BOOKS.findItem("item-manoplas-de-forca-do-ogro").minimumAbilities()).containsEntry("FOR", 19);
        assertThat(BOOKS.findItem("item-cinturao-de-forca-do-gigante-do-fogo").minimumAbilities()).containsEntry("FOR", 25);
        assertThat(BOOKS.findItem("item-pocao-de-cura-maior").healDice()).isEqualTo("4d4");
        assertThat(BOOKS.findItem("item-amuleto-de-protecao-contra-deteccao-e-localizacao")).isNotNull();
    }

    @Test
    void readsEverySpellWithItsMechanics() {
        assertThat(BOOKS.spells()).hasSize(361).allSatisfy(s -> {
            assertThat(s.castingTime()).isNotBlank();
            assertThat(s.range()).isNotBlank();
            assertThat(s.duration()).isNotBlank();
            assertThat(s.description()).isNotBlank();
        });
        Spell fireball = BOOKS.spell("bola-de-fogo");
        assertThat(fireball.level()).isEqualTo(3);
        assertThat(fireball.rangeM()).isEqualTo(45);
        assertThat(fireball.shape()).isEqualTo(Spell.Shape.SPHERE);
        assertThat(fireball.sizeM()).isEqualTo(6);
        assertThat(fireball.saveAbility()).isEqualTo("DES");
        assertThat(fireball.halfOnSave()).isTrue();
        assertThat(fireball.dice()).isEqualTo("8d6");
        assertThat(fireball.scalingDice()).isEqualTo("1d6");
        assertThat(fireball.classes()).containsExactly("Feiticeiro", "Mago");
        Spell cure = BOOKS.spell("curar-ferimentos");
        assertThat(cure.healing()).isTrue();
        assertThat(cure.addsAbilityModifier()).isTrue();
        assertThat(BOOKS.spell("raio-de-fogo").attackRoll()).isTrue();
        assertThat(BOOKS.spell("bencao").concentration()).isTrue();
    }

    @Test
    void readsMonsterStatBlocks() {
        assertThat(BOOKS.monsters()).hasSizeGreaterThan(420).extracting(Monster::id)
                .contains("tarrasque", "vampiro", "abolete", "pantera-deslocadora", "rei-rainha-do-povo-lagarto", "sucubo-incubo");
        Monster goblin = BOOKS.monsters().stream().filter(m -> m.id().equals("goblin")).findFirst().orElseThrow();
        assertThat(goblin.armorClass()).isEqualTo(15);
        assertThat(goblin.hitPoints()).isEqualTo(7);
        assertThat(goblin.abilities().dexterity()).isEqualTo(14);
        assertThat(goblin.attacks()).containsExactly(
                new Attack("Cimitarra", 1.5, null, null, 4, "1d6", 2, "cortante"),
                new Attack("Arco Curto", null, 24.0, 96.0, 4, "1d6", 2, "perfurante"));
        Monster dragon = BOOKS.monsters().stream().filter(m -> m.id().equals("dragao-vermelho-adulto")).findFirst().orElseThrow();
        assertThat(dragon.proficiencyBonus()).isEqualTo(6);
        assertThat(dragon.saves()).containsEntry("CON", 13);
        assertThat(dragon.attacks().getFirst().dice()).isEqualTo("2d10 + 3d6");
        assertThat(BOOKS.monsters()).flatExtracting(Monster::attacks).extracting(a -> ((Attack) a).name())
                .noneMatch(n -> n.contains("AÇÕES") || n.contains(")"));
    }

    @Test
    void readsTheWeaponTable() {
        assertThat(BOOKS.weapons()).hasSize(36);
        Weapon dagger = BOOKS.findWeapon("adaga");
        assertThat(dagger.finesse()).isTrue();
        assertThat(dagger.reachM()).isEqualTo(1.5);
        assertThat(dagger.longRangeM()).isEqualTo(18);
        assertThat(BOOKS.findWeapon("espada-longa").versatileDice()).isEqualTo("1d10");
        assertThat(BOOKS.findWeapon("glaive").reachM()).isEqualTo(3);
        assertThat(BOOKS.findWeapon("arco-longo").reachM()).isNull();
    }

    @Test
    void splitsTheWholeBookIntoSections() {
        assertThat(BOOKS.sections()).anyMatch(s -> s.title().equals("Cobertura") && s.page() == 196)
                .anyMatch(s -> s.title().equals("Agarrado") && s.text().startsWith("• O deslocamento"))
                .extracting(Section::chapter).anyMatch(c -> c.startsWith("Capítulo 1:"))
                .anyMatch(c -> c.startsWith("Capítulo 9")).anyMatch(c -> c.startsWith("Apêndice E"));
    }

    @Test
    void missingFolderLeavesAnEmptyCompendium() {
        assertThat(new Compendium(Path.of("nao-existe")).spells()).isEmpty();
    }

    @Test
    void monstersKeepTheirDefenses() {
        var byName = BOOKS.monsters().stream().collect(java.util.stream.Collectors.toMap(m -> m.id(), m -> m, (a, b) -> a));
        assertThat(byName.get("vrock").defenses().resist()).contains("fogo", "cortante");
        assertThat(byName.get("vrock").defenses().onlyNonMagical()).isTrue();
        assertThat(byName.get("vrock").defenses().magicResistance()).isTrue();
        assertThat(byName.get("vrock").defenses().conditions()).containsExactly("ENVENENADO");
        assertThat(byName.get("esqueleto").defenses().vulnerable()).containsExactly("concussão");
        assertThat(byName.get("orc").defenses()).isEqualTo(com.tebm.v3.token.Defenses.NONE);
        long defended = BOOKS.monsters().stream().filter(m -> !m.defenses().equals(com.tebm.v3.token.Defenses.NONE)).count();
        assertThat(defended).isGreaterThan(100);
    }

    @Test
    void defensesOfThingsTheCreatureMakesAreNotItsOwn() {
        assertThat(BOOKS.findMonster("ettercap").defenses()).isEqualTo(com.tebm.v3.token.Defenses.NONE);
        assertThat(BOOKS.findMonster("goblin").defenses().magicResistance()).isFalse();
        assertThat(BOOKS.findMonster("elemental-do-fogo").details()).doesNotContain("DROW");
    }

    @Test
    void monstersBringTheirPowersAndSpells() {
        Power breath = power("dragao-de-bronze-adulto", "Sopro Elétrico");
        assertThat(breath.dice()).isEqualTo("12d10");
        assertThat(breath.saveAbility()).isEqualTo("DES");
        assertThat(breath.saveDc()).isEqualTo(19);
        assertThat(breath.halfOnSave()).isTrue();
        assertThat(breath.pool().recovery()).isEqualTo(Pool.Rest.RECHARGE);
        assertThat(power("dragao-de-bronze-adulto", "Sopro Repulsivo").pool()).isEqualTo(breath.pool());
        Power wings = power("dragao-vermelho-adulto", "Ataque com Asas");
        assertThat(wings.cost()).isEqualTo(2);
        assertThat(wings.pool().max()).isEqualTo(3);
        assertThat(Pool.returnsEachTurn(wings.pool().id())).isTrue();
        assertThat(power("carnical", "Efeito de Garras").condition()).isEqualTo(Condition.PARALISADO);
        assertThat(power("deva", "Toque Curativo").dice()).isEqualTo("4d8");
        Monster lich = BOOKS.findMonster("lich");
        assertThat(lich.casting().slots()).containsExactly(4, 3, 3, 3, 3, 1, 1, 1, 1);
        assertThat(lich.casting().ability()).isEqualTo("INT");
        assertThat(lich.spells()).contains("bola-de-fogo", "dedo-da-morte");
        assertThat(BOOKS.monsters()).flatExtracting(Monster::powers).hasSizeGreaterThan(450)
                .extracting(p -> ((Power) p).name()).noneMatch(n -> ((String) n).isBlank());
    }

    private static Power power(String monster, String name) {
        return BOOKS.findMonster(monster).powers().stream().filter(p -> p.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void readsDivineTalentsWithTheirRequirements() {
        assertThat(BOOKS.divineTalents()).hasSize(37).allSatisfy(t -> assertThat(t.text()).isNotBlank());
        DivineTalent annihilate = BOOKS.findDivineTalent("ataque-aniquilador");
        assertThat(annihilate.minRank()).isEqualTo(10);
        assertThat(annihilate.abilities()).containsExactly("FOR");
        assertThat(annihilate.score()).isEqualTo(22);
        assertThat(BOOKS.findDivineTalent("alterar-realidade").abilities()).containsExactlyInAnyOrder("CAR", "INT", "SAB");
        assertThat(BOOKS.findDivineTalent("monge-divino").requiredClass()).isEqualTo(com.tebm.v3.character.CharacterClass.MONGE);
        assertThat(BOOKS.findDivineTalent("poderio-divino").requirement()).isNull();
        assertThat(BOOKS.divine()).extracting(Section::title).contains("Aura Divina", "Ações Divinas", "Poderio Divino");
    }
}
