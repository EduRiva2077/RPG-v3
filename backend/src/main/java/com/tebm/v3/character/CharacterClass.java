package com.tebm.v3.character;

import com.tebm.v3.token.AbilityScores;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Classes do Livro do Jogador, capítulo 3. pages são as páginas do PDF em que a classe é descrita. */
public enum CharacterClass implements ClassTraits {
    BARBARO("Bárbaro", 12, List.of("FOR", "CON"), null, Casting.NONE,
            EnumSet.complementOf(EnumSet.of(Proficiency.ARMADURA_PESADA)), Set.of(), 2, 46, 50),
    BARDO("Bardo", 8, List.of("DES", "CAR"), "CAR", Casting.FULL,
            EnumSet.of(Proficiency.ARMAS_SIMPLES, Proficiency.ARMADURA_LEVE), Weapons.AGILE, 3, 51, 55),
    BRUXO("Bruxo", 8, List.of("SAB", "CAR"), "CAR", Casting.PACT,
            EnumSet.of(Proficiency.ARMAS_SIMPLES, Proficiency.ARMADURA_LEVE), Set.of(), 2, 56, 62),
    CLERIGO("Clérigo", 8, List.of("SAB", "CAR"), "SAB", Casting.FULL,
            EnumSet.complementOf(EnumSet.of(Proficiency.ARMADURA_PESADA, Proficiency.ARMAS_MARCIAIS)), Set.of(), 2, 63, 70),
    DRUIDA("Druida", 8, List.of("INT", "SAB"), "SAB", Casting.FULL,
            EnumSet.of(Proficiency.ARMADURA_LEVE, Proficiency.ARMADURA_MEDIA, Proficiency.ESCUDO), Weapons.DRUID, 2, 71, 76),
    FEITICEIRO("Feiticeiro", 6, List.of("CON", "CAR"), "CAR", Casting.FULL,
            EnumSet.noneOf(Proficiency.class), Weapons.ARCANE, 2, 77, 81),
    GUERREIRO("Guerreiro", 10, List.of("FOR", "CON"), null, Casting.NONE,
            EnumSet.allOf(Proficiency.class), Set.of(), 2, 82, 87),
    LADINO("Ladino", 8, List.of("DES", "INT"), null, Casting.NONE,
            EnumSet.of(Proficiency.ARMAS_SIMPLES, Proficiency.ARMADURA_LEVE), Weapons.AGILE, 4, 88, 92),
    MAGO("Mago", 6, List.of("INT", "SAB"), "INT", Casting.FULL,
            EnumSet.noneOf(Proficiency.class), Weapons.ARCANE, 2, 93, 100),
    MONGE("Monge", 8, List.of("FOR", "DES"), null, Casting.NONE,
            EnumSet.of(Proficiency.ARMAS_SIMPLES), Set.of("espada-curta"), 2, 101, 106),
    PALADINO("Paladino", 10, List.of("SAB", "CAR"), "CAR", Casting.HALF,
            EnumSet.allOf(Proficiency.class), Set.of(), 2, 107, 113),
    PATRULHEIRO("Patrulheiro", 10, List.of("FOR", "DES"), "SAB", Casting.HALF,
            EnumSet.complementOf(EnumSet.of(Proficiency.ARMADURA_PESADA)), Set.of(), 3, 114, 120),
    /** Criada pelo Mestre: os traços vêm da forja, em CustomClass; estes valores só cobrem a falta dela. */
    PROPRIA("Classe própria", 8, List.of("CON", "CAR"), null, Casting.NONE, EnumSet.noneOf(Proficiency.class), Set.of(), 2, 0, 0);

    private static final class Weapons {
        static final Set<String> AGILE = Set.of("besta-de-mao", "espada-longa", "rapieira", "espada-curta");
        // "beste-leve" é como a tabela do livro grafa a besta leve.
        static final Set<String> ARCANE = Set.of("adaga", "dardo", "funda", "bordao", "beste-leve");
        static final Set<String> DRUID = Set.of("porrete", "adaga", "dardo", "azagaia", "maca", "bordao", "cimitarra",
                "foice-curta", "funda", "lanca");
    }

    /** Multiclasse, capítulo 6: mínimo de 13 em todas de um dos grupos. */
    private List<List<String>> requirements() {
        return switch (this) {
            case BARBARO -> List.of(List.of("FOR"));
            case BARDO, BRUXO, FEITICEIRO -> List.of(List.of("CAR"));
            case CLERIGO, DRUIDA -> List.of(List.of("SAB"));
            case GUERREIRO -> List.of(List.of("FOR"), List.of("DES"));
            case LADINO -> List.of(List.of("DES"));
            case MAGO -> List.of(List.of("INT"));
            case MONGE, PATRULHEIRO -> List.of(List.of("DES", "SAB"));
            case PALADINO -> List.of(List.of("FOR", "CAR"));
            case PROPRIA -> List.of(List.of());
        };
    }

    /** null quando os valores permitem combinar esta classe com outra. */
    public String multiclassRefusal(AbilityScores a) {
        return requirements().stream().anyMatch(all -> all.stream().allMatch(code -> a.score(code) >= 13)) ? null
                : "Multiclasse com " + label + " exige 13 em "
                        + String.join(" ou ", requirements().stream().map(all -> String.join(" e ", all)).toList());
    }

    /** O que se ganha ao entrar na classe depois da primeira. */
    public Set<Proficiency> multiclassProficiencies() {
        return switch (this) {
            case BARBARO -> EnumSet.of(Proficiency.ESCUDO, Proficiency.ARMAS_SIMPLES, Proficiency.ARMAS_MARCIAIS);
            case BARDO, LADINO -> EnumSet.of(Proficiency.ARMADURA_LEVE);
            case BRUXO -> EnumSet.of(Proficiency.ARMADURA_LEVE, Proficiency.ARMAS_SIMPLES);
            case CLERIGO, DRUIDA -> EnumSet.of(Proficiency.ARMADURA_LEVE, Proficiency.ARMADURA_MEDIA, Proficiency.ESCUDO);
            case GUERREIRO, PALADINO, PATRULHEIRO -> EnumSet.complementOf(EnumSet.of(Proficiency.ARMADURA_PESADA));
            case MONGE -> EnumSet.of(Proficiency.ARMAS_SIMPLES);
            case FEITICEIRO, MAGO, PROPRIA -> EnumSet.noneOf(Proficiency.class);
        };
    }

    /** Espaços por nível de conjurador; a posição 0 é o 1º nível de magia. */
    private static final int[][] FULL_SLOTS = {
            {2}, {3}, {4, 2}, {4, 3}, {4, 3, 2}, {4, 3, 3}, {4, 3, 3, 1}, {4, 3, 3, 2}, {4, 3, 3, 3, 1},
            {4, 3, 3, 3, 2}, {4, 3, 3, 3, 2, 1}, {4, 3, 3, 3, 2, 1}, {4, 3, 3, 3, 2, 1, 1}, {4, 3, 3, 3, 2, 1, 1},
            {4, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 2, 1, 1, 1, 1},
            {4, 3, 3, 3, 3, 1, 1, 1, 1}, {4, 3, 3, 3, 3, 2, 1, 1, 1}, {4, 3, 3, 3, 3, 2, 2, 1, 1}};

    private final String label;
    private final int hitDie;
    private final List<String> saves;
    private final String spellAbility;
    private final Casting casting;
    private final Set<Proficiency> proficiencies;
    private final Set<String> weapons;
    private final int skillChoices;
    private final int firstPage;
    private final int lastPage;

    CharacterClass(String label, int hitDie, List<String> saves, String spellAbility, Casting casting,
                   Set<Proficiency> proficiencies, Set<String> weapons, int skillChoices, int firstPage, int lastPage) {
        this.label = label;
        this.hitDie = hitDie;
        this.saves = saves;
        this.spellAbility = spellAbility;
        this.casting = casting;
        this.proficiencies = proficiencies;
        this.weapons = weapons;
        this.skillChoices = skillChoices;
        this.firstPage = firstPage;
        this.lastPage = lastPage;
    }

    static int[] slots(Casting casting, int level) {
        return switch (casting) {
            case NONE -> new int[9];
            case FULL -> fullCasterSlots(level);
            case HALF -> fullCasterSlots(level < 2 ? 0 : (level + 1) / 2);
            case THIRD -> thirdCasterSlots(level);
            case PACT -> {
                int[] slots = new int[9];
                if (level > 0) {
                    slots[Math.min(5, (level + 1) / 2) - 1] = level == 1 ? 1 : level < 11 ? 2 : level < 17 ? 3 : 4;
                }
                yield slots;
            }
        };
    }

    @Override
    public Casting casting() {
        return casting;
    }

    @Override
    public String spellList() {
        return label;
    }

    /** As do livro; PROPRIA fica de fora. */
    public static List<CharacterClass> official() {
        return Arrays.stream(values()).filter(c -> c != PROPRIA).toList();
    }

    static int[] fullCasterSlots(int level) {
        int[] slots = new int[9];
        if (level > 0) {
            int[] row = FULL_SLOTS[level - 1];
            System.arraycopy(row, 0, slots, 0, row.length);
        }
        return slots;
    }

    /** Cavaleiro Arcano e Trapaceiro Arcano. */
    static int[] thirdCasterSlots(int level) {
        return fullCasterSlots(level < 3 ? 0 : (level + 2) / 3);
    }

    /** Ataque Extra. O do Bardo e o do Bruxo dependem de subclasse e invocação: entram na ficha. */
    public int attacksPerAction(int level) {
        return switch (this) {
            case GUERREIRO -> level >= 20 ? 4 : level >= 11 ? 3 : level >= 5 ? 2 : 1;
            case BARBARO, MONGE, PALADINO, PATRULHEIRO -> level >= 5 ? 2 : 1;
            default -> 1;
        };
    }

    public boolean increasesAbilityAt(int level) {
        return level == 4 || level == 8 || level == 12 || level == 16 || level == 19
                || (this == GUERREIRO && (level == 6 || level == 14)) || (this == LADINO && level == 10);
    }

    public Set<Proficiency> proficiencies() {
        return proficiencies;
    }

    public Set<String> weapons() {
        return weapons;
    }

    public int skillChoices() {
        return skillChoices;
    }

    public int firstPage() {
        return firstPage;
    }

    public int lastPage() {
        return lastPage;
    }

    public static int proficiencyBonus(int level) {
        return 2 + (Math.max(1, level) - 1) / 4;
    }

    public String label() {
        return label;
    }

    public int hitDie() {
        return hitDie;
    }

    public List<String> saves() {
        return saves;
    }

    public String spellAbility() {
        return spellAbility;
    }
}
