package com.tebm.v3.token;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

@Converter
public class ConditionSetConverter implements AttributeConverter<Set<Condition>, String> {

    @Override
    public String convertToDatabaseColumn(Set<Condition> conditions) {
        return conditions == null ? null
                : conditions.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<Condition> convertToEntityAttribute(String value) {
        if (value == null) {
            return null;
        }
        Set<Condition> set = EnumSet.noneOf(Condition.class);
        Arrays.stream(value.split(",")).filter(s -> !s.isEmpty()).map(Condition::valueOf).forEach(set::add);
        return Collections.unmodifiableSet(set);
    }
}
