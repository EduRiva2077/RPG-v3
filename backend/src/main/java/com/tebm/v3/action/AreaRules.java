package com.tebm.v3.action;

import com.tebm.v3.action.ActionDtos.Area;
import com.tebm.v3.compendium.Spell;
import com.tebm.v3.token.Token;

import static com.tebm.v3.scene.CellSet.SQUARE_M;

/** Áreas de efeito: Livro do Jogador, capítulo 10 (PDF p. 204). */
final class AreaRules {

    private AreaRules() {
    }

    /** null para magias sem área. Cone, linha e aura nascem no conjurador e apontam para x/y. */
    static Area area(Spell spell, Token caster, double x, double y) {
        if (spell.shape() == null || spell.sizeM() == null) {
            return null;
        }
        double angle = Math.toDegrees(Math.atan2(y - caster.getY(), x - caster.getX()));
        boolean directional = spell.shape() == Spell.Shape.CONE || spell.shape() == Spell.Shape.LINE;
        if (directional || spell.fromCaster()) {
            if (spell.shape() == Spell.Shape.CUBE) {
                // O cubo encosta no conjurador por uma das faces.
                double off = (spell.sizeM() + caster.getSize().spaceM()) / 2;
                boolean horizontal = Math.abs(x - caster.getX()) >= Math.abs(y - caster.getY());
                return new Area(spell.shape(), spell.sizeM(),
                        caster.getX() + (horizontal ? Math.copySign(off, x - caster.getX()) : 0),
                        caster.getY() + (horizontal ? 0 : Math.copySign(off, y - caster.getY())), 0);
            }
            return new Area(spell.shape(), spell.sizeM(), caster.getX(), caster.getY(), angle);
        }
        return new Area(spell.shape(), spell.sizeM(), x, y, 0);
    }

    /** O token é atingido se o centro de qualquer quadrado que ocupa está dentro. */
    static boolean hits(Area area, Token token, Token caster) {
        boolean self = token.getId().equals(caster.getId());
        boolean bornOnCaster = area.x() == caster.getX() && area.y() == caster.getY();
        if (self && bornOnCaster) {
            return false;
        }
        int n = Math.max(1, (int) Math.round(token.getSize().spaceM() / SQUARE_M));
        for (int row = 0; row < n; row++) {
            for (int column = 0; column < n; column++) {
                double px = token.getX() + (column - (n - 1) / 2.0) * SQUARE_M - area.x();
                double py = token.getY() + (row - (n - 1) / 2.0) * SQUARE_M - area.y();
                if (contains(area, px, py, caster)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contains(Area area, double px, double py, Token caster) {
        double a = Math.toRadians(area.angle());
        double along = px * Math.cos(a) + py * Math.sin(a);
        double across = Math.abs(-px * Math.sin(a) + py * Math.cos(a));
        double e = 0.01;
        double edge = caster.getSize().spaceM() / 2;
        return switch (area.shape()) {
            case SPHERE, CYLINDER -> Math.hypot(px, py) <= area.sizeM() + e;
            case CUBE -> Math.max(Math.abs(px), Math.abs(py)) <= area.sizeM() / 2 + e;
            // A largura do cone em um ponto é igual à distância até a origem.
            case CONE -> along > e && along <= area.sizeM() + edge + e && across <= along / 2 + SQUARE_M / 4;
            case LINE -> along > e && along <= area.sizeM() + edge + e && across <= SQUARE_M / 2 + e;
        };
    }
}
