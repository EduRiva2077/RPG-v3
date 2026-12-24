package com.tebm.v3.character;

/** Grupos de proficiência que uma classe concede ou que o Mestre libera na ficha (talento, multiclasse). */
public enum Proficiency {
    ARMAS_SIMPLES("Armas simples"), ARMAS_MARCIAIS("Armas marciais"), ARMADURA_LEVE("Armaduras leves"),
    ARMADURA_MEDIA("Armaduras médias"), ARMADURA_PESADA("Armaduras pesadas"), ESCUDO("Escudos");

    private final String label;

    Proficiency(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
