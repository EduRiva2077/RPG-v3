package com.tebm.v3.character;

import com.tebm.v3.token.CreatureSize;

import java.util.Set;

/** Raças do capítulo 2 com o que a mesa usa: tamanho, deslocamento e armas. O resto vai nos valores da ficha. */
public enum Race {
    ANAO_DA_COLINA("Anão da colina", CreatureSize.MEDIUM, 7.5, Weapons.DWARF),
    ANAO_DA_MONTANHA("Anão da montanha", CreatureSize.MEDIUM, 7.5, Weapons.DWARF),
    ALTO_ELFO("Alto elfo", CreatureSize.MEDIUM, 9, Weapons.ELF),
    ELFO_DA_FLORESTA("Elfo da floresta", CreatureSize.MEDIUM, 10.5, Weapons.ELF),
    DROW("Elfo negro (drow)", CreatureSize.MEDIUM, 9, Set.of("rapieira", "espada-curta", "besta-de-mao")),
    HALFLING_PES_LEVES("Halfling pés-leves", CreatureSize.SMALL, 7.5, Set.of()),
    HALFLING_ROBUSTO("Halfling robusto", CreatureSize.SMALL, 7.5, Set.of()),
    HUMANO("Humano", CreatureSize.MEDIUM, 9, Set.of()),
    DRACONATO("Draconato", CreatureSize.MEDIUM, 9, Set.of()),
    GNOMO_DA_FLORESTA("Gnomo da floresta", CreatureSize.SMALL, 7.5, Set.of()),
    GNOMO_DAS_ROCHAS("Gnomo das rochas", CreatureSize.SMALL, 7.5, Set.of()),
    MEIO_ELFO("Meio-elfo", CreatureSize.MEDIUM, 9, Set.of()),
    MEIO_ORC("Meio-orc", CreatureSize.MEDIUM, 9, Set.of()),
    TIEFLING("Tiefling", CreatureSize.MEDIUM, 9, Set.of()),
    OUTRA("Outra", CreatureSize.MEDIUM, 9, Set.of());

    private static final class Weapons {
        static final Set<String> DWARF = Set.of("machado-de-batalha", "machadinha", "martelo-leve", "martelo-de-guerra");
        static final Set<String> ELF = Set.of("espada-longa", "espada-curta", "arco-curto", "arco-longo");
    }

    private final String label;
    private final CreatureSize size;
    private final double speedM;
    private final Set<String> weapons;

    Race(String label, CreatureSize size, double speedM, Set<String> weapons) {
        this.label = label;
        this.size = size;
        this.speedM = speedM;
        this.weapons = weapons;
    }

    public String label() {
        return label;
    }

    public CreatureSize size() {
        return size;
    }

    public double speedM() {
        return speedM;
    }

    Set<String> weapons() {
        return weapons;
    }
}
