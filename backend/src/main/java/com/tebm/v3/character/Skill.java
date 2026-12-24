package com.tebm.v3.character;

/** Perícias do Livro do Jogador, capítulo 7. */
public enum Skill {
    ACROBACIA("Acrobacia", "DES"), ADESTRAR_ANIMAIS("Adestrar Animais", "SAB"), ARCANISMO("Arcanismo", "INT"),
    ATLETISMO("Atletismo", "FOR"), ATUACAO("Atuação", "CAR"), ENGANACAO("Enganação", "CAR"),
    FURTIVIDADE("Furtividade", "DES"), HISTORIA("História", "INT"), INTIMIDACAO("Intimidação", "CAR"),
    INTUICAO("Intuição", "SAB"), INVESTIGACAO("Investigação", "INT"), MEDICINA("Medicina", "SAB"),
    NATUREZA("Natureza", "INT"), PERCEPCAO("Percepção", "SAB"), PERSUASAO("Persuasão", "CAR"),
    PRESTIDIGITACAO("Prestidigitação", "DES"), RELIGIAO("Religião", "INT"), SOBREVIVENCIA("Sobrevivência", "SAB");

    private final String label;
    private final String ability;

    Skill(String label, String ability) {
        this.label = label;
        this.ability = ability;
    }

    public String label() {
        return label;
    }

    public String ability() {
        return ability;
    }
}
