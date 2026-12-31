package com.tebm.v3.asset;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Tipo e tamanho lidos do cabeçalho, sem abrir a imagem: um arquivo pequeno pode declarar bilhões de pixels.
 * Olha os bytes, não o nome nem o tipo declarado: assim SVG e HTML nunca são servidos como imagem.
 */
record ImageHeader(String contentType, long width, long height) {

    static Optional<ImageHeader> read(byte[] bytes) {
        try {
            ByteBuffer b = ByteBuffer.wrap(bytes);
            return (bytes[0] & 0xFF) == 0x89 ? png(b) : (bytes[0] & 0xFF) == 0xFF ? jpeg(b) : webp(b.order(ByteOrder.LITTLE_ENDIAN));
        } catch (IndexOutOfBoundsException e) { // cortado antes do fim do cabeçalho
            return Optional.empty();
        }
    }

    private static Optional<ImageHeader> png(ByteBuffer b) {
        return b.getLong(0) == 0x89504E470D0A1A0AL && text(b, 12).equals("IHDR")
                ? of("image/png", Integer.toUnsignedLong(b.getInt(16)), Integer.toUnsignedLong(b.getInt(20))) : Optional.empty();
    }

    /** O tamanho está no primeiro segmento SOF; os outros são pulados. */
    private static Optional<ImageHeader> jpeg(ByteBuffer b) {
        if (b.getShort(0) != (short) 0xFFD8) {
            return Optional.empty();
        }
        int at = 2;
        while ((b.get(at) & 0xFF) == 0xFF) {
            int marker = b.get(at + 1) & 0xFF;
            if (marker == 0xFF) { // preenchimento
                at++;
                continue;
            }
            if (marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                return of("image/jpeg", Short.toUnsignedLong(b.getShort(at + 7)), Short.toUnsignedLong(b.getShort(at + 5)));
            }
            at += 2 + Math.max(2, Short.toUnsignedInt(b.getShort(at + 2)));
        }
        return Optional.empty();
    }

    private static Optional<ImageHeader> webp(ByteBuffer b) {
        if (!text(b, 0).equals("RIFF") || !text(b, 8).equals("WEBP")) {
            return Optional.empty();
        }
        return switch (text(b, 12)) {
            case "VP8 " -> of("image/webp", b.getShort(26) & 0x3FFF, b.getShort(28) & 0x3FFF);
            case "VP8L" -> of("image/webp", (b.getInt(21) & 0x3FFF) + 1, (b.getInt(21) >>> 14 & 0x3FFF) + 1);
            case "VP8X" -> of("image/webp", (b.getInt(24) & 0xFFFFFF) + 1, (b.getInt(26) >>> 8) + 1);
            default -> Optional.empty();
        };
    }

    private static Optional<ImageHeader> of(String type, long width, long height) {
        return width > 0 && height > 0 ? Optional.of(new ImageHeader(type, width, height)) : Optional.empty();
    }

    private static String text(ByteBuffer b, int at) {
        byte[] four = new byte[4];
        b.get(at, four);
        return new String(four, StandardCharsets.US_ASCII);
    }
}
