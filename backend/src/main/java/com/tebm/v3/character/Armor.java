package com.tebm.v3.character;

/** Tabela Armaduras, capítulo 5. maxDexterity limita o modificador de Destreza somado à CA. */
public enum Armor {
    NENHUMA("Sem armadura", null, 10, 99, 0),
    ACOLCHOADA("Acolchoada", Proficiency.ARMADURA_LEVE, 11, 99, 0),
    COURO("Couro", Proficiency.ARMADURA_LEVE, 11, 99, 0),
    COURO_BATIDO("Couro batido", Proficiency.ARMADURA_LEVE, 12, 99, 0),
    GIBAO_DE_PELES("Gibão de peles", Proficiency.ARMADURA_MEDIA, 12, 2, 0),
    CAMISAO_DE_MALHA("Camisão de malha", Proficiency.ARMADURA_MEDIA, 13, 2, 0),
    BRUNEA("Brunea", Proficiency.ARMADURA_MEDIA, 14, 2, 0),
    PEITORAL("Peitoral", Proficiency.ARMADURA_MEDIA, 14, 2, 0),
    MEIA_ARMADURA("Meia-armadura", Proficiency.ARMADURA_MEDIA, 15, 2, 0),
    COTA_DE_ANEIS("Cota de anéis", Proficiency.ARMADURA_PESADA, 14, 0, 0),
    COTA_DE_MALHA("Cota de malha", Proficiency.ARMADURA_PESADA, 16, 0, 13),
    COTA_DE_TALAS("Cota de talas", Proficiency.ARMADURA_PESADA, 17, 0, 15),
    PLACAS("Placas", Proficiency.ARMADURA_PESADA, 18, 0, 15);

    private final String label;
    private final Proficiency proficiency;
    private final int base;
    private final int maxDexterity;
    private final int minStrength;

    Armor(String label, Proficiency proficiency, int base, int maxDexterity, int minStrength) {
        this.label = label;
        this.proficiency = proficiency;
        this.base = base;
        this.maxDexterity = maxDexterity;
        this.minStrength = minStrength;
    }

    public String label() {
        return label;
    }

    /** null para quem não veste armadura. */
    public Proficiency proficiency() {
        return proficiency;
    }

    public int base() {
        return base;
    }

    int armorClass(int dexterity) {
        return base + Math.min(maxDexterity, dexterity);
    }

    public int minStrength() {
        return minStrength;
    }

    boolean heavy() {
        return proficiency == Proficiency.ARMADURA_PESADA;
    }
}
