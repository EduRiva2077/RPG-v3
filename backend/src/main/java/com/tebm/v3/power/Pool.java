package com.tebm.v3.power;

/** Usos que se gastam e voltam no descanso. Vários poderes podem dividir a mesma reserva. */
public record Pool(String id, String label, int max, Rest recovery) {

    /** TURN volta no começo do turno de quem usa; RECHARGE, quando o d6 do Mestre alcança o valor em label. */
    public enum Rest { SHORT, LONG, TURN, RECHARGE }

    private static final String EACH_TURN = "turno-";

    public static Pool turn(String id, String label, int max) {
        return new Pool(EACH_TURN + id, label, max, Rest.TURN);
    }

    /** O token só guarda os ids: o prefixo diz quais voltam no começo do turno. */
    public static boolean returnsEachTurn(String id) {
        return id.startsWith(EACH_TURN);
    }

    /** Os pontos de chi já têm coluna própria no token. */
    public static final String KI = "chi";
}
