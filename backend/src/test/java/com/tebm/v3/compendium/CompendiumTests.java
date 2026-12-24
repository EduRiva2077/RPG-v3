package com.tebm.v3.compendium;

import com.tebm.v3.token.Attack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Confere a leitura de docs/rules contra valores conhecidos dos livros. */
class CompendiumTests {

    private static final Compendium BOOKS = new Compendium(Path.of("../docs/rules"));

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
        assertThat(BOOKS.monsters()).hasSizeGreaterThan(340);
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
}
