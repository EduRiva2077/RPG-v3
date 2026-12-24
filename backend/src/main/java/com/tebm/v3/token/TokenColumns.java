package com.tebm.v3.token;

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
