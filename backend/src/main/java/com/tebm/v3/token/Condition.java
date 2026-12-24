package com.tebm.v3.token;

/** Condições do Livro do Jogador, Apêndice A. Exaustão fica de fora por enquanto: ela tem níveis. */
public enum Condition {
    AGARRADO("Agarrado", true),
    AMEDRONTADO("Amedrontado", false),
    ATORDOADO("Atordoado", true),
    CAIDO("Caído", false),
    CEGO("Cego", false),
    ENFEITICADO("Enfeitiçado", false),
    ENVENENADO("Envenenado", false),
    IMPEDIDO("Impedido", true),
    INCAPACITADO("Incapacitado", false),
    INCONSCIENTE("Inconsciente", true),
    INVISIVEL("Invisível", false),
    PARALISADO("Paralisado", true),
    PETRIFICADO("Petrificado", true),
    SURDO("Surdo", false);

    private final String label;
    private final boolean preventsMovement;

    Condition(String label, boolean preventsMovement) {
        this.label = label;
        this.preventsMovement = preventsMovement;
    }

    public String label() {
        return label;
    }

    /** Criatura incapacitada não realiza ações nem reações. */
    public boolean preventsActions() {
        return switch (this) {
            case ATORDOADO, INCAPACITADO, INCONSCIENTE, PARALISADO, PETRIFICADO -> true;
            default -> false;
        };
    }

    public boolean preventsMovement() {
        return preventsMovement;
    }
}
