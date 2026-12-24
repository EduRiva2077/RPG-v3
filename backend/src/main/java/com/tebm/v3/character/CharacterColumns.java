package com.tebm.v3.character;

import com.fasterxml.jackson.core.type.TypeReference;
import com.tebm.v3.common.JsonColumn;
import com.tebm.v3.token.TokenState;
import jakarta.persistence.Converter;

final class CharacterColumns {

    private CharacterColumns() {
    }

    @Converter
    static class Sheet extends JsonColumn<CharacterSheet> {
        Sheet() {
            super(new TypeReference<>() { });
        }
    }

    @Converter
    static class Vitals extends JsonColumn<TokenState> {
        Vitals() {
            super(new TypeReference<>() { });
        }

        @Override
        public String convertToDatabaseColumn(TokenState value) {
            return value == null ? null : super.convertToDatabaseColumn(value);
        }

        @Override
        public TokenState convertToEntityAttribute(String value) {
            return value == null ? null : super.convertToEntityAttribute(value);
        }
    }
}
