package com.tebm.v3.power;

import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.Condition;

/**
 * Poder de classe, subclasse ou da forja. Os dados são físicos: dice diz o que rolar e o Mestre informa a soma.
 *
 * @param cost         quanto gasta da reserva; variableCost deixa o Mestre escolher
 * @param amount       o que o número faz nos alvos; BUDGET reparte uma quantia de cura entre eles
 * @param budget       quantia de BUDGET; null usa o que resta na reserva e gasta o que for repartido
 * @param condition    condição de quem falha na resistência (ou de todos, sem saveAbility)
 * @param effect       efeito que fica nos alvos
 * @param extraAction  devolve a ação do turno
 */
public record Power(String id, String name, String source, Cost economy, Pool pool, int cost, boolean variableCost,
                    Targets targets, Double rangeM, Amount amount, String dice, int bonus, Integer budget, String damageType,
                    String saveAbility, int saveDc, boolean halfOnSave, Condition condition, ActiveEffect effect,
                    boolean extraAction, String note) {

    public enum Cost { FREE, ACTION, BONUS, REACTION }

    public enum Targets { SELF, ONE, MANY }

    public enum Amount { NONE, HEAL, TEMPORARY, DAMAGE, BUDGET }

    static Builder of(String id, String name, String source, Cost economy) {
        return new Builder(id, name, source, economy);
    }

    static final class Builder {
        private final String id;
        private final String name;
        private final String source;
        private final Cost economy;
        private Pool pool;
        private int cost = 1;
        private boolean variable;
        private Targets targets = Targets.SELF;
        private Double range;
        private Amount amount = Amount.NONE;
        private String dice;
        private int bonus;
        private Integer budget;
        private String type;
        private String save;
        private int dc;
        private boolean half;
        private Condition condition;
        private ActiveEffect effect;
        private boolean extraAction;
        private String note;

        private Builder(String id, String name, String source, Cost economy) {
            this.id = id;
            this.name = name;
            this.source = source;
            this.economy = economy;
        }

        Builder pool(Pool p) {
            pool = p;
            return this;
        }

        Builder cost(int n) {
            cost = n;
            return this;
        }

        Builder variable() {
            variable = true;
            return this;
        }

        Builder one(double metres) {
            targets = Targets.ONE;
            range = metres;
            return this;
        }

        Builder many(double metres) {
            targets = Targets.MANY;
            range = metres;
            return this;
        }

        Builder heal(String dice, int bonus) {
            amount = Amount.HEAL;
            this.dice = dice;
            this.bonus = bonus;
            return this;
        }

        Builder temporary(int n) {
            amount = Amount.TEMPORARY;
            bonus = n;
            return this;
        }

        Builder damage(String dice, int bonus, String type) {
            amount = Amount.DAMAGE;
            this.dice = dice;
            this.bonus = bonus;
            this.type = type;
            return this;
        }

        Builder budget(Integer total) {
            amount = Amount.BUDGET;
            budget = total;
            return this;
        }

        Builder save(String ability, int dc) {
            save = ability;
            this.dc = dc;
            return this;
        }

        Builder half() {
            half = true;
            return this;
        }

        Builder condition(Condition c) {
            condition = c;
            return this;
        }

        Builder effect(ActiveEffect.Builder e) {
            effect = e.build();
            return this;
        }

        Builder extraAction() {
            extraAction = true;
            return this;
        }

        Builder note(String text) {
            note = text;
            return this;
        }

        Power build() {
            return new Power(id, name, source, economy, pool, cost, variable, targets, range, amount, dice, bonus, budget, type,
                    save, dc, half, condition, effect, extraAction, note);
        }
    }
}
