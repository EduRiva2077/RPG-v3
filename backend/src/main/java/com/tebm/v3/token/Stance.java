package com.tebm.v3.token;

/** Ação que dura até o início do próximo turno do token. */
public enum Stance {
    ESQUIVANDO("Esquivando"),
    DESENGAJADO("Desengajado");

    private final String label;

    Stance(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
