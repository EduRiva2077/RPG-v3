package com.tebm.v3.scene;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Base64;
import java.util.BitSet;
import java.util.Collection;

/**
 * Conjunto imutável de quadrados do mapa, numerados linha a linha. Trafega em base64:
 * o bit n fica no byte n/8, do menos para o mais significativo.
 */
public final class CellSet {

    public static final double SQUARE_M = 1.5;
    static final CellSet EMPTY = new CellSet(new BitSet());

    private final BitSet bits;

    private CellSet(BitSet bits) {
        this.bits = bits;
    }

    static int count(double metres) {
        return (int) Math.ceil(metres / SQUARE_M - 0.001);
    }

    public static CellSet all(int size) {
        BitSet bits = new BitSet(size);
        bits.set(0, size);
        return new CellSet(bits);
    }

    public static CellSet none() {
        return EMPTY;
    }

    public static CellSet decode(String base64) {
        return base64.isEmpty() ? EMPTY : new CellSet(BitSet.valueOf(Base64.getDecoder().decode(base64)));
    }

    public String encode() {
        return Base64.getEncoder().encodeToString(bits.toByteArray());
    }

    public boolean contains(int cell) {
        return bits.get(cell);
    }

    CellSet and(CellSet other) {
        BitSet next = (BitSet) bits.clone();
        next.and(other.bits);
        return new CellSet(next);
    }

    public boolean isEmpty() {
        return bits.isEmpty();
    }

    CellSet with(Collection<Integer> cells, boolean value, int limit) {
        BitSet next = (BitSet) bits.clone();
        cells.stream().filter(c -> c >= 0 && c < limit).forEach(c -> next.set(c, value));
        return new CellSet(next);
    }

    CellSet resized(int oldColumns, int newColumns, int newRows) {
        BitSet next = new BitSet();
        bits.stream().filter(c -> c % oldColumns < newColumns && c / oldColumns < newRows)
                .forEach(c -> next.set(c / oldColumns * newColumns + c % oldColumns));
        return new CellSet(next);
    }

    @Converter
    public static class Column implements AttributeConverter<CellSet, String> {
        @Override
        public String convertToDatabaseColumn(CellSet cells) {
            return cells.encode();
        }

        @Override
        public CellSet convertToEntityAttribute(String value) {
            return decode(value);
        }
    }
}
