package com.tebm.v3.token;

import com.tebm.v3.divine.DivineSheet;
import com.fasterxml.jackson.core.type.TypeReference;
import com.tebm.v3.common.JsonColumn;
import jakarta.persistence.Converter;

import java.util.List;
import java.util.Map;

/** Conversores das listas da ficha. */
final class TokenColumns {

    private TokenColumns() {
    }

    @Converter
    static class Attacks extends JsonColumn<List<Attack>> {
        Attacks() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Strings extends JsonColumn<List<String>> {
        Strings() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Numbers extends JsonColumn<List<Integer>> {
        Numbers() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Bonuses extends JsonColumn<Map<String, Integer>> {
        Bonuses() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Effects extends JsonColumn<List<ActiveEffect>> {
        Effects() {
            super(new TypeReference<>() { });
        }
    }

    /** Coluna nula = sem defesas. */
    @Converter
    static class Defense extends JsonColumn<Defenses> {
        Defense() {
            super(new TypeReference<>() { });
        }

        @Override
        public Defenses convertToEntityAttribute(String value) {
            return value == null ? Defenses.NONE : super.convertToEntityAttribute(value);
        }
    }

    /** Coluna nula = conjuração pela tabela da classe. */
    @Converter
    static class Casting extends JsonColumn<CastingSheet> {
        Casting() {
            super(new TypeReference<>() { });
        }

        @Override
        public String convertToDatabaseColumn(CastingSheet value) {
            return value == null ? null : super.convertToDatabaseColumn(value);
        }

        @Override
        public CastingSheet convertToEntityAttribute(String value) {
            return value == null ? null : super.convertToEntityAttribute(value);
        }
    }

    /** Coluna nula = mortal. */
    @Converter
    static class Divine extends JsonColumn<DivineSheet> {
        Divine() {
            super(new TypeReference<>() { });
        }

        @Override
        public String convertToDatabaseColumn(DivineSheet value) {
            return value == null ? null : super.convertToDatabaseColumn(value);
        }

        @Override
        public DivineSheet convertToEntityAttribute(String value) {
            return value == null ? null : super.convertToEntityAttribute(value);
        }
    }

    /** Coluna nula = turno ainda sem gastos. */
    @Converter
    static class Use extends JsonColumn<TurnUse> {
        Use() {
            super(new TypeReference<>() { });
        }

        @Override
        public TurnUse convertToEntityAttribute(String value) {
            return value == null ? TurnUse.FRESH : super.convertToEntityAttribute(value);
        }
    }
}
