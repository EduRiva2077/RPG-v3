package com.tebm.v3.power;

import com.tebm.v3.token.ActiveEffect;
import com.tebm.v3.token.Condition;

/**
 * Poder de classe, subclasse ou da forja. Os dados são físicos: dice diz o que rolar e o Mestre informa a soma.
 *
 * @param cost         quanto gasta da reserva; variableCost deixa o Mestre escolher
 * @param amount       o que o número faz nos alvos; BUDGET reparte uma quantia de cura entre eles
 *                     (FELL derruba a 0 PV quem falha)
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

    public enum Amount { NONE, HEAL, TEMPORARY, DAMAGE, BUDGET, FELL }

    /** O mesmo poder causando o dano máximo, sem dados a rolar. */
    public Power maximized() {
        return amount != Amount.DAMAGE || dice == null ? this : new Power(id, name, source, economy, pool, cost, variableCost, targets,
                rangeM, amount, null, bonus + maximum(dice), budget, damageType, saveAbility, saveDc, halfOnSave, condition, effect,
                extraAction, note);
    }

    /** O maior resultado de "2d6 + 1d8"; 0 sem dados. */
    public static int maximum(String dice) {
        int total = 0;
        for (String part : dice == null ? new String[0] : dice.split(" \\+ ")) {
            String[] d = part.split("d");
            total += Integer.parseInt(d[0]) * (d.length > 1 ? Integer.parseInt(d[1]) : 1);
        }
        return total;
    }

    public static Builder of(String id, String name, String source, Cost economy) {
        return new Builder(id, name, source, economy);
    }

    public static final class Builder {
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

        public Builder pool(Pool p) {
            pool = p;
            return this;
        }

        public Builder cost(int n) {
            cost = n;
            return this;
        }

        public Builder variable() {
            variable = true;
            return this;
        }

        public Builder one(double metres) {
            targets = Targets.ONE;
            range = metres;
            return this;
        }

        public Builder many(double metres) {
            targets = Targets.MANY;
            range = metres;
            return this;
        }

        public Builder heal(String dice, int bonus) {
            amount = Amount.HEAL;
            this.dice = dice;
            this.bonus = bonus;
            return this;
        }

        public Builder temporary(int n) {
            amount = Amount.TEMPORARY;
            bonus = n;
            return this;
        }

        public Builder damage(String dice, int bonus, String type) {
            amount = Amount.DAMAGE;
            this.dice = dice;
            this.bonus = bonus;
            this.type = type;
            return this;
        }

        /** Derruba a 0 PV. */
        public Builder fell() {
            amount = Amount.FELL;
            return this;
        }

        public Builder budget(Integer total) {
            amount = Amount.BUDGET;
            budget = total;
            return this;
        }

        public Builder save(String ability, int dc) {
            save = ability;
            this.dc = dc;
            return this;
        }

        public Builder half() {
            half = true;
            return this;
        }

        public Builder condition(Condition c) {
            condition = c;
            return this;
        }

        public Builder effect(ActiveEffect.Builder e) {
            effect = e.build();
            return this;
        }

        public Builder extraAction() {
            extraAction = true;
            return this;
        }

        public Builder note(String text) {
            note = text;
            return this;
        }

        public Power build() {
            return new Power(id, name, source, economy, pool, cost, variable, targets, range, amount, dice, bonus, budget, type,
                    save, dc, half, condition, effect, extraAction, note);
        }
    }
}
