package com.tebm.v3.token;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Algo que altera as jogadas de uma criatura por um tempo: fúria, bênção, um poder da forja.
 * rounds conta os turnos dela (null = até o Mestre tirar). once acaba no próximo ataque que ela fizer.
 * strengthOnly limita ataque e dano a golpes corpo a corpo com Força.
 */
public record ActiveEffect(
        String id, @NotBlank @Size(max = 80) String name, @Min(1) @Max(1000) Integer rounds,
        @Min(-20) @Max(20) int attackBonus, @Min(-50) @Max(50) int damageBonus,
        @Pattern(regexp = "\\d{1,2}d\\d{1,3}") String extraDice, @Min(-20) @Max(20) int armorBonus,
        @Min(-20) @Max(20) int saveBonus, @Min(-30) @Max(60) double speedBonusM, Edge attacks, Edge attackedBy,
        @Size(max = 13) List<String> resist, boolean strengthOnly, boolean blocksSpells, boolean once,
        @Size(max = 300) String note
) {

    public enum Edge { ADVANTAGE, DISADVANTAGE }

    public ActiveEffect {
        resist = resist == null ? List.of() : List.copyOf(resist);
    }

    /** Cópia com id próprio, pronta para entrar em um token. */
    public ActiveEffect start() {
        return with(UUID.randomUUID().toString(), rounds);
    }

    /** null quando o tempo acabou. */
    ActiveEffect tick() {
        return rounds == null ? this : rounds <= 1 ? null : with(id, rounds - 1);
    }

    private ActiveEffect with(String id, Integer rounds) {
        return new ActiveEffect(id, name, rounds, attackBonus, damageBonus, extraDice, armorBonus, saveBonus, speedBonusM,
                attacks, attackedBy, resist, strengthOnly, blocksSpells, once, note);
    }

    public static Builder named(String name) {
        return new Builder(name);
    }

    /** Para o catálogo de poderes: a maioria dos efeitos usa um ou dois campos. */
    public static final class Builder {
        private final String name;
        private Integer rounds;
        private int attack;
        private int damage;
        private int armor;
        private int save;
        private double speed;
        private String dice;
        private Edge attacks;
        private Edge attackedBy;
        private List<String> resist;
        private boolean strengthOnly;
        private boolean blocksSpells;
        private boolean once;
        private String note;

        private Builder(String name) {
            this.name = name;
        }

        public Builder rounds(int n) {
            rounds = n;
            return this;
        }

        public Builder attack(int n) {
            attack = n;
            return this;
        }

        public Builder damage(int n) {
            damage = n;
            return this;
        }

        public Builder armor(int n) {
            armor = n;
            return this;
        }

        public Builder save(int n) {
            save = n;
            return this;
        }

        public Builder speed(double metres) {
            speed = metres;
            return this;
        }

        public Builder dice(String d) {
            dice = d;
            return this;
        }

        public Builder attacks(Edge e) {
            attacks = e;
            return this;
        }

        public Builder attackedBy(Edge e) {
            attackedBy = e;
            return this;
        }

        public Builder resist(List<String> types) {
            resist = types;
            return this;
        }

        public Builder strengthOnly() {
            strengthOnly = true;
            return this;
        }

        public Builder blocksSpells() {
            blocksSpells = true;
            return this;
        }

        public Builder once() {
            once = true;
            return this;
        }

        public Builder note(String text) {
            note = text;
            return this;
        }

        public ActiveEffect build() {
            return new ActiveEffect(null, name, rounds, attack, damage, dice, armor, save, speed, attacks, attackedBy, resist,
                    strengthOnly, blocksSpells, once, note);
        }
    }
}
