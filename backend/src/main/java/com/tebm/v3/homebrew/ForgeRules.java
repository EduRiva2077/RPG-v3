package com.tebm.v3.homebrew;

import com.tebm.v3.character.CharacterClass;
import com.tebm.v3.character.ClassTraits.Casting;
import com.tebm.v3.character.Proficiency;
import com.tebm.v3.character.Subclass;
import com.tebm.v3.common.RuleViolationException;
import com.tebm.v3.homebrew.HomebrewDtos.HomebrewResponse;
import com.tebm.v3.item.Item;
import com.tebm.v3.item.Item.Type;
import com.tebm.v3.token.CreatureSize;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** O molde do livro para o que o Mestre cria: a mesma estrutura que as raças, classes e itens oficiais seguem. */
final class ForgeRules {

    private static final Set<String> ABILITIES = Set.of("FOR", "DES", "CON", "INT", "SAB", "CAR");
    /** Toda classe do livro tem uma resistência de cada grupo. */
    private static final Set<String> STRONG = Set.of("DES", "CON", "SAB");

    private ForgeRules() {
    }

    static void check(CustomRace r, HomebrewResponse forge) {
        require(r.size() == CreatureSize.SMALL || r.size() == CreatureSize.MEDIUM, "Raças de jogador são Pequenas ou Médias.");
        require(ABILITIES.containsAll(r.increases().keySet()), "Habilidade desconhecida nos aumentos.");
        int sum = r.increases().values().stream().mapToInt(i -> i).sum();
        boolean human = sum == 6 && r.increases().size() == 6;
        require(sum <= 4 || human, "Os aumentos da raça somam no máximo 4 pontos, ou 1 em cada uma das seis habilidades.");
        unique(r.name(), r.id(), forge.races().stream().map(x -> new Named(x.id(), x.name())), "raça");
        features(r.features(), forge);
    }

    static void check(CustomClass c, HomebrewResponse forge) {
        require(List.of(6, 8, 10, 12).contains(c.hitDie()), "O dado de vida é d6, d8, d10 ou d12.");
        require(c.saves().stream().filter(STRONG::contains).count() == 1 && new HashSet<>(c.saves()).size() == 2,
                "Escolha uma resistência entre Destreza, Constituição e Sabedoria e outra entre Força, Inteligência e Carisma.");
        require(new HashSet<>(c.primary()).size() == c.primary().size(), "A habilidade principal está repetida.");
        require(CharacterClass.official().stream().noneMatch(x -> x.label().equalsIgnoreCase(c.name())), "Já existe essa classe no livro.");
        unique(c.name(), c.id(), forge.classes().stream().map(x -> new Named(x.id(), x.name())), "classe");
        require(c.extraAttacks().stream().allMatch(l -> l >= 5), "Ataque Extra começa no 5º nível.");
        if (c.casting() != Casting.NONE) {
            require(c.spellAbility() != null, "Escolha a habilidade de conjuração.");
            require(c.spellList() == null || CharacterClass.official().stream().anyMatch(x -> x.spellAbility() != null && x.label().equals(c.spellList())),
                    "A lista de magias é a de uma classe conjuradora do livro.");
            boolean full = c.casting() == Casting.FULL || c.casting() == Casting.PACT;
            require(c.hitDie() <= (full ? 8 : 10), full ? "Conjuradores completos usam no máximo d8 de vida."
                    : "Meio conjuradores usam no máximo d10 de vida.");
            require(c.extraAttacks().size() <= (full ? 0 : 1), full ? "Conjuradores completos só ganham Ataque Extra por subclasse."
                    : "Meio conjuradores ganham um Ataque Extra só.");
        }
        features(c.features(), forge);
    }

    static void check(CustomSubclass s, HomebrewResponse forge) {
        CharacterClass official = CharacterClass.official().stream().filter(c -> c.label().equals(s.ofClass())).findFirst().orElse(null);
        require(official != null || forge.classes().stream().anyMatch(c -> c.name().equals(s.ofClass())), "Escolha a classe da subclasse.");
        require(official == null || Subclass.find(official, s.name()) == null, "Já existe essa subclasse no livro.");
        unique(s.name(), s.id(), forge.subclasses().stream().filter(x -> x.ofClass().equals(s.ofClass()))
                .map(x -> new Named(x.id(), x.name())), "subclasse de " + s.ofClass());
        features(s.features(), forge);
    }

    static void check(CustomBackground b, HomebrewResponse forge) {
        unique(b.name(), b.id(), forge.backgrounds().stream().map(x -> new Named(x.id(), x.name())), "antecedente");
    }

    static void check(Item i, HomebrewResponse forge) {
        require(ABILITIES.containsAll(i.minimumAbilities().keySet()), "Habilidade desconhecida.");
        require(i.type() != Type.ARMA || i.weaponId() != null, "Escolha a arma que este item é.");
        require((i.type() == Type.ARMADURA) == (i.armor() != null), i.type() == Type.ARMADURA ? "Informe o tipo e a CA da armadura."
                : "Só itens do tipo armadura têm CA própria.");
        if (i.armor() != null) {
            Proficiency type = i.armor().type();
            int most = type == Proficiency.ARMADURA_LEVE ? 12 : type == Proficiency.ARMADURA_MEDIA ? 15 : 18;
            require(type == Proficiency.ARMADURA_LEVE || type == Proficiency.ARMADURA_MEDIA || type == Proficiency.ARMADURA_PESADA,
                    "A armadura é leve, média ou pesada.");
            require(i.armor().base() <= most, type.label() + " têm CA base de no máximo " + most + ". O que passar disso é bônus mágico.");
        }
        require(!i.consumable() || !(i.armorClassBonus() > 0 || i.saveBonus() > 0 || i.speedBonusM() > 0 || !i.minimumAbilities().isEmpty()
                || i.attunement() || i.powerId() != null), "Um item gasto ao usar não dá bônus contínuo nem exige sintonização.");
        require(i.consumable() || !i.heals(), "Para curar ao usar, marque que o item é gasto.");
        require(i.powerId() == null || hasPower(i.powerId(), forge), "O poder deste item não existe mais na forja.");
        unique(i.name(), i.id(), forge.items().stream().map(x -> new Named(x.id(), x.name())), "item");
    }

    private static void features(List<CustomFeature> features, HomebrewResponse forge) {
        require(features.stream().map(CustomFeature::powerId).filter(Objects::nonNull).allMatch(p -> hasPower(p, forge)),
                "Uma característica usa um poder que não existe mais na forja.");
    }

    private static boolean hasPower(String id, HomebrewResponse forge) {
        return forge.powers().stream().anyMatch(p -> p.id().equals(id));
    }

    private record Named(String id, String name) {
    }

    private static void unique(String name, String id, Stream<Named> others, String what) {
        require(others.noneMatch(o -> !o.id().equals(id) && o.name().equalsIgnoreCase(name)), "A forja já tem " + what + " com esse nome.");
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new RuleViolationException(message);
        }
    }
}
