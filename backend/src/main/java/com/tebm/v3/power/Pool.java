package com.tebm.v3.power;

/** Usos que se gastam e voltam no descanso. Vários poderes podem dividir a mesma reserva. */
public record Pool(String id, String label, int max, Rest recovery) {

    public enum Rest { SHORT, LONG }

    /** Os pontos de chi já têm coluna própria no token. */
    public static final String KI = "chi";
}
