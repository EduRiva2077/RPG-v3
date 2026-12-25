package com.tebm.v3.movement;

import com.tebm.v3.movement.MovementRules.Point;
import com.tebm.v3.scene.Scene;
import com.tebm.v3.token.Condition;
import com.tebm.v3.token.Token;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

import static com.tebm.v3.scene.CellSet.SQUARE_M;

/** Caminho mais barato entre dois pontos, com terreno difícil e criaturas no meio. */
final class PathFinder {

    /** squares conta quadrados percorridos; costM já inclui terreno difícil e rastejar. */
    record Path(List<Point> points, double distanceM, double costM) {
    }

    private final Scene scene;
    private final Token mover;
    private final List<Token> others;
    private final int span;
    private final int crawl;

    PathFinder(Scene scene, Token mover, List<Token> all) {
        this.scene = scene;
        this.mover = mover;
        this.others = all.stream().filter(o -> !o.getId().equals(mover.getId()) && !o.isOutOfFight()).toList();
        this.span = Math.max(1, (int) Math.round(mover.getSize().spaceM() / SQUARE_M));
        this.crawl = mover.getConditions().contains(Condition.CAIDO) ? 1 : 0;
    }

    /** null quando não há passagem. */
    Path find(Point target) {
        return scene.isGridEnabled() ? onGrid(target) : straight(target);
    }

    private Path onGrid(Point target) {
        int columns = scene.columns() - span + 1;
        int rows = scene.rows() - span + 1;
        int start = cell(mover.getX(), mover.getY(), columns, rows);
        int goal = cell(target.x(), target.y(), columns, rows);
        double[] best = new double[columns * rows];
        int[] previous = new int[columns * rows];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        java.util.Arrays.fill(previous, -1);
        // extra por quadrado: -1 bloqueado, 0 livre, 1 difícil; calculado uma vez por quadrado
        byte[] extra = new byte[columns * rows];
        java.util.Arrays.fill(extra, (byte) -2);
        record Node(int cell, double cost) {
        }
        PriorityQueue<Node> queue = new PriorityQueue<>((a, b) -> Double.compare(a.cost(), b.cost()));
        best[start] = 0;
        queue.add(new Node(start, 0));
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            if (node.cell() == goal) {
                break;
            }
            if (node.cost() > best[node.cell()]) {
                continue;
            }
            int c = node.cell() % columns;
            int r = node.cell() / columns;
            for (int dr = -1; dr <= 1; dr++) {
                for (int dc = -1; dc <= 1; dc++) {
                    int nc = c + dc;
                    int nr = r + dr;
                    if ((dc == 0 && dr == 0) || nc < 0 || nr < 0 || nc >= columns || nr >= rows) {
                        continue;
                    }
                    int next = nr * columns + nc;
                    if (extra[next] == -2) {
                        extra[next] = (byte) extraCost(center(nc), center(nr));
                    }
                    if (extra[next] < 0) {
                        continue;
                    }
                    // A diagonal custa o mesmo; o milésimo só faz preferir a linha reta em empates.
                    double cost = node.cost() + 1 + extra[next] + crawl + (dc != 0 && dr != 0 ? 0.0001 : 0);
                    if (cost < best[next]) {
                        best[next] = cost;
                        previous[next] = node.cell();
                        queue.add(new Node(next, cost));
                    }
                }
            }
        }
        if (best[goal] == Double.MAX_VALUE) {
            return null;
        }
        List<Point> points = new ArrayList<>();
        for (int at = goal; at >= 0; at = previous[at]) {
            points.add(new Point(center(at % columns), center(at / columns)));
        }
        Collections.reverse(points);
        return new Path(points, (points.size() - 1) * SQUARE_M, Math.round(best[goal]) * SQUARE_M);
    }

    private Path straight(Point target) {
        double length = Math.hypot(target.x() - mover.getX(), target.y() - mover.getY());
        int steps = (int) Math.ceil(length / 0.25);
        double cost = 0;
        for (int i = 1; i <= steps; i++) {
            double t = (i - 0.5) / steps;
            int extra = extraCost(mover.getX() + (target.x() - mover.getX()) * t,
                    mover.getY() + (target.y() - mover.getY()) * t);
            if (extra < 0) {
                return null;
            }
            cost += length / steps * (1 + extra + crawl);
        }
        return new Path(List.of(new Point(mover.getX(), mover.getY()), target), length, cost);
    }

    /** -1 não passa; 1 terreno difícil ou espaço de outra criatura; 0 livre. */
    private int extraCost(double x, double y) {
        double half = mover.getSize().spaceM() / 2;
        if (MovementRules.hitsScenery(scene, x, y, half)) {
            return -1;
        }
        int extra = 0;
        for (Token other : others) {
            double reach = half + other.getSize().spaceM() / 2 - 0.001;
            if (Math.abs(other.getX() - x) < reach && Math.abs(other.getY() - y) < reach) {
                boolean hostile = mover.isHostileTo(other);
                if (hostile && Math.abs(other.getSize().ordinal() - mover.getSize().ordinal()) < 2) {
                    return -1;
                }
                extra = 1;
            }
        }
        for (int row = index(y - half); row <= index(y + half - 0.01) && extra == 0; row++) {
            for (int column = index(x - half); column <= index(x + half - 0.01); column++) {
                if (column >= 0 && column < scene.columns() && scene.isDifficult(column, row)) {
                    extra = 1;
                }
            }
        }
        return extra;
    }

    private static int index(double metres) {
        return (int) Math.floor(metres / SQUARE_M);
    }

    private double center(int cell) {
        return (cell + span / 2.0) * SQUARE_M;
    }

    private int cell(double x, double y, int columns, int rows) {
        int c = (int) Math.round(x / SQUARE_M - span / 2.0);
        int r = (int) Math.round(y / SQUARE_M - span / 2.0);
        return Math.max(0, Math.min(rows - 1, r)) * columns + Math.max(0, Math.min(columns - 1, c));
    }
}
