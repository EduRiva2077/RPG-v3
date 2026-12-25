package com.tebm.v3.movement;

import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Attack;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Stance;
import com.tebm.v3.token.Token;

import java.util.List;
import java.util.Optional;

import static com.tebm.v3.scene.CellSet.SQUARE_M;

/**
 * Regras de movimento do D&D 5e (2014), sem banco nem HTTP.
 * Fonte: docs/rules/engine/02-movimento-e-distancia.md.
 *
 * Com grid, o token encaixa nos quadrados de 1,5 m, contorna obstáculos e a diagonal custa um quadrado.
 * Sem grid, a posição é livre e o trajeto é a reta em metros.
 */
public final class MovementRules {

    private static final double EPSILON = 0.001;

    public record Point(double x, double y) {
    }

    /**
     * @param reason     por que não pode (null quando allowed)
     * @param costM      custo do trajeto; maior que a distância em terreno difícil ou rastejando
     * @param usedM      movimento gasto no turno depois deste trajeto
     * @param remainingM quanto sobra; negativo quando passa do deslocamento
     * @param limited    true quando o deslocamento do turno está sendo cobrado
     * @param path       trajeto a desenhar, do início ao fim
     * @param warnings   consequências que não impedem o movimento, como ataques de oportunidade
     */
    public record Move(boolean allowed, String reason, double x, double y, double distanceM, double costM,
                       double usedM, double speedM, double remainingM, boolean limited, List<Point> path,
                       List<String> warnings) {
    }

    private MovementRules() {
    }

    /** Modo Mestre: arruma a cena livremente, só respeitando os limites do mapa. */
    public static Move place(Scene scene, Token token, double x, double y) {
        Point target = settle(scene, token, x, y);
        double distance = round(straightDistance(scene, token, target));
        double speed = token.movementAllowanceM();
        return new Move(true, null, target.x(), target.y(), distance, distance, token.getMovementUsedM(), speed,
                speed - token.getMovementUsedM(), false, List.of(new Point(token.getX(), token.getY()), target), List.of());
    }

    /** Modo Jogar: caminho, terreno, condições, ocupação de espaço e, em combate, turno e deslocamento. */
    public static Move play(Scene scene, Token token, List<Token> all, double x, double y) {
        Point target = settle(scene, token, x, y);
        PathFinder.Path path = new PathFinder(scene, token, all).find(target);
        double distance = path == null ? straightDistance(scene, token, target) : path.distanceM();
        double cost = path == null ? distance : path.costM();
        boolean limited = scene.inCombat();
        double speed = token.movementAllowanceM();
        double used = round(limited ? token.getMovementUsedM() + cost : cost);
        double remaining = round(speed - used);
        String reason = refusal(scene, token, all, target, limited && remaining < -EPSILON);
        if (reason == null && path == null) {
            reason = scene.getWalls().isEmpty() && scene.getProps().isEmpty() ? "Caminho bloqueado por inimigos" : "Caminho bloqueado";
        }
        List<Point> points = path == null ? List.of(new Point(token.getX(), token.getY()), target) : path.points();
        return new Move(reason == null, reason, target.x(), target.y(), round(distance), round(cost), used, speed,
                remaining, limited, points, reason == null && limited ? opportunityAttacks(token, all, points) : List.of());
    }

    /** Hostis cujo alcance o token abandona em algum ponto do trajeto. */
    private static List<String> opportunityAttacks(Token token, List<Token> all, List<Point> path) {
        if (token.getStance() == Stance.DESENGAJADO) {
            return List.of();
        }
        return all.stream()
                .filter(o -> o.isHostileTo(token) && o.getHitPoints() > 0)
                .filter(o -> o.getConditions().stream().noneMatch(c -> c.preventsActions() || c == Condition.CEGO))
                .filter(o -> token.getConditions().stream().noneMatch(c -> c == Condition.INVISIVEL))
                .filter(o -> {
                    double reach = o.getAttacks().stream().filter(a -> a.reachM() != null)
                            .mapToDouble(Attack::reachM).max().orElse(SQUARE_M);
                    double limit = reach - SQUARE_M + (o.getSize().spaceM() + token.getSize().spaceM()) / 2 + EPSILON;
                    boolean inside = false;
                    for (Point p : path) {
                        boolean near = Math.max(Math.abs(p.x() - o.getX()), Math.abs(p.y() - o.getY())) <= limit;
                        if (inside && !near) {
                            return true;
                        }
                        inside = near;
                    }
                    return false;
                })
                .map(o -> "Ataque de oportunidade de " + o.getName()).toList();
    }

    /** Procura em quadrados cada vez mais distantes do ponto pedido. */
    public static Optional<Point> nearestFreeSpot(Scene scene, Token token, List<Token> others, double x, double y) {
        int maxRing = (int) Math.ceil(Math.max(scene.getWidthM(), scene.getHeightM()) / SQUARE_M);
        for (int ring = 0; ring <= maxRing; ring++) {
            for (int dy = -ring; dy <= ring; dy++) {
                for (int dx = -ring; dx <= ring; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != ring) {
                        continue;
                    }
                    Point p = settle(scene, token, x + dx * SQUARE_M, y + dy * SQUARE_M);
                    if (occupant(token, others, p).isEmpty() && !hitsScenery(scene, p.x(), p.y(), token.getSize().spaceM() / 2)) {
                        return Optional.of(p);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static String refusal(Scene scene, Token token, List<Token> all, Point target, boolean overBudget) {
        if (scene.inCombat() && !token.getId().equals(scene.getActiveTokenId())) {
            return "Não é o turno de " + token.getName();
        }
        if (token.getHitPoints() == 0) {
            return token.getName() + " está com 0 PV";
        }
        Optional<Condition> blocking = token.getConditions().stream()
                .filter(Condition::preventsMovement).sorted().findFirst();
        if (blocking.isPresent()) {
            return token.getName() + " está " + blocking.get().label().toLowerCase();
        }
        Optional<Token> occupant = occupant(token, all, target);
        if (occupant.isPresent()) {
            return "Espaço ocupado por " + occupant.get().getName();
        }
        if (hitsScenery(scene, target.x(), target.y(), token.getSize().spaceM() / 2)) {
            return "O espaço está bloqueado";
        }
        return overBudget ? "Além do deslocamento" : null;
    }

    /** O espaço de meia largura half centrado no ponto encosta em parede ou objeto sólido. */
    static boolean hitsScenery(Scene scene, double x, double y, double half) {
        for (int row = (int) Math.floor((y - half + 0.01) / SQUARE_M); row <= (int) Math.floor((y + half - 0.01) / SQUARE_M); row++) {
            for (int c = (int) Math.floor((x - half + 0.01) / SQUARE_M); c <= (int) Math.floor((x + half - 0.01) / SQUARE_M); c++) {
                if (c >= 0 && row >= 0 && c < scene.columns() && row < scene.rows() && scene.isBlocked(c, row)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Optional<Token> occupant(Token mover, List<Token> all, Point p) {
        return all.stream()
                .filter(o -> !o.getId().equals(mover.getId()) && !o.isOutOfFight())
                .filter(o -> {
                    double reach = (o.getSize().spaceM() + mover.getSize().spaceM()) / 2 - EPSILON;
                    return Math.abs(o.getX() - p.x()) < reach && Math.abs(o.getY() - p.y()) < reach;
                })
                .findFirst();
    }

    private static Point settle(Scene scene, Token token, double x, double y) {
        double space = token.getSize().spaceM();
        return new Point(
                settleAxis(x, space, scene.getWidthM(), scene.isGridEnabled()),
                settleAxis(y, space, scene.getHeightM(), scene.isGridEnabled()));
    }

    private static double settleAxis(double center, double space, double limit, boolean grid) {
        if (!grid) {
            return Math.max(space / 2, Math.min(limit - space / 2, center));
        }
        // Criaturas miúdas ficam no centro do próprio quadrado.
        double footprint = Math.max(space, SQUARE_M);
        long lastSquare = Math.max(0, (long) Math.floor((limit - footprint) / SQUARE_M + EPSILON));
        long square = Math.round((center - footprint / 2) / SQUARE_M);
        return Math.max(0, Math.min(lastSquare, square)) * SQUARE_M + footprint / 2;
    }

    private static double straightDistance(Scene scene, Token token, Point to) {
        double dx = Math.abs(to.x() - token.getX());
        double dy = Math.abs(to.y() - token.getY());
        return scene.isGridEnabled()
                ? Math.round(Math.max(dx, dy) / SQUARE_M) * SQUARE_M
                : Math.hypot(dx, dy);
    }

    private static double round(double meters) {
        return Math.round(meters * 100) / 100.0;
    }
}
