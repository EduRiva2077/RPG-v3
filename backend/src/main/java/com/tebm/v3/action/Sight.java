package com.tebm.v3.action;

import com.tebm.v3.scene.CellSet;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Token;

/** Cobertura total: paredes e portas fechadas entre duas criaturas. Objetos soltos ficam como cobertura do Mestre. */
final class Sight {

    private static final double STEP_M = 0.2;

    private Sight() {
    }

    /** Basta ver o centro ou um dos cantos do alvo. */
    static boolean blocked(Scene scene, Token from, Token to) {
        if (scene.getWalls().isEmpty() && scene.getProps().isEmpty()) {
            return false;
        }
        double half = to.getSize().spaceM() / 2 - 0.1;
        for (double[] p : new double[][]{{0, 0}, {-half, -half}, {half, -half}, {-half, half}, {half, half}}) {
            if (clear(scene, from.getX(), from.getY(), to.getX() + p[0], to.getY() + p[1])) {
                return false;
            }
        }
        return true;
    }

    private static boolean clear(Scene scene, double x1, double y1, double x2, double y2) {
        int steps = (int) Math.ceil(Math.hypot(x2 - x1, y2 - y1) / STEP_M);
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            if (scene.isWall((int) ((x1 + (x2 - x1) * t) / CellSet.SQUARE_M), (int) ((y1 + (y2 - y1) * t) / CellSet.SQUARE_M))) {
                return false;
            }
        }
        return true;
    }
}
