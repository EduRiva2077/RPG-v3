package com.tebm.v3.character;

/** Estilos de luta com efeito em números fixos; os outros ficam por conta do Mestre. */
public enum FightingStyle {
    ARQUEARIA("Arquearia"), COMBATE_COM_DUAS_ARMAS("Combate com duas armas"), DEFESA("Defesa"), DUELISMO("Duelismo");

    private final String label;

    FightingStyle(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
