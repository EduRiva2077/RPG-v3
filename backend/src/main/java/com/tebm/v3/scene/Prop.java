package com.tebm.v3.scene;

import java.util.UUID;

/** Objeto do cenário; x e y são o centro em metros e angle a rotação em graus. open só importa para portas. */
public record Prop(UUID id, Type type, double x, double y, int angle, boolean open) {

    public enum Type {
        ARVORE("Árvore", true), ARBUSTO("Arbusto", false), PEDRA("Pedra", true), COLUNA("Coluna", true),
        PORTA("Porta", true), TOCHA("Tocha", false), FOGUEIRA("Fogueira", true), BARRIL("Barril", true),
        CAIXOTE("Caixote", true), BAU("Baú", true), MESA("Mesa", true), ESTANTE("Estante", true), ALTAR("Altar", true),
        ESTATUA("Estátua", true), LAPIDE("Lápide", true), CRISTAL("Cristal", true), POCO("Poço", true), TENDA("Tenda", true);

        private final String label;
        private final boolean solid;

        Type(String label, boolean solid) {
            this.label = label;
            this.solid = solid;
        }

        public String label() {
            return label;
        }

        public boolean solid() {
            return solid;
        }
    }

    public Prop opened() {
        return new Prop(id, type, x, y, angle, true);
    }

    boolean blocks() {
        return type.solid() && !(type == Type.PORTA && open);
    }
}
