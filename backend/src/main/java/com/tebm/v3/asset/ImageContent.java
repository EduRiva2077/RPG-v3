package com.tebm.v3.asset;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Confere se a imagem está inteira, sem nunca guardá-la aberta na memória. PNG: cada bloco, o CRC e todas as linhas. JPEG:
 * todos os segmentos e a decodificação. WebP: só a estrutura, porque o Java não traz decodificador; pixels trocados com o
 * tamanho certo passam, e o navegador mostra a imagem com defeito.
 */
final class ImageContent {

    private static final int SAMPLE = 64;
    /** Início de cada passada do Adam7: x, y, passo em x, passo em y. */
    private static final int[][] ADAM7 = {{0, 0, 8, 8}, {4, 0, 8, 8}, {0, 4, 4, 8}, {2, 0, 4, 4}, {0, 2, 2, 4}, {1, 0, 2, 2}, {0, 1, 1, 2}};

    private ImageContent() {
    }

    /** Uma por vez: um JPEG progressivo grande usa dezenas de MB enquanto é lido. */
    static synchronized boolean isWhole(byte[] bytes, ImageHeader header) {
        try {
            return switch (header.contentType()) {
                case "image/png" -> png(bytes, (int) header.width(), (int) header.height());
                case "image/jpeg" -> jpegEnds(bytes) && jpegDecodes(bytes);
                default -> webp(bytes);
            };
        } catch (IndexOutOfBoundsException | IllegalArgumentException | DataFormatException | IOException e) {
            return false;
        }
    }

    private static boolean png(byte[] bytes, int width, int height) throws DataFormatException {
        ByteBuffer b = ByteBuffer.wrap(bytes);
        int depth = b.get(24);
        int channels = switch (b.get(25)) {
            case 0, 3 -> 1;
            case 2 -> 3;
            case 4 -> 2;
            case 6 -> 4;
            default -> 0;
        };
        boolean depthFits = switch (b.get(25)) {
            case 0 -> depth == 1 || depth == 2 || depth == 4 || depth == 8 || depth == 16;
            case 3 -> depth == 1 || depth == 2 || depth == 4 || depth == 8;
            default -> depth == 8 || depth == 16;
        };
        int interlace = b.get(28);
        if (b.getInt(8) != 13 || channels == 0 || !depthFits || b.get(26) != 0 || b.get(27) != 0 || interlace < 0 || interlace > 1) {
            return false;
        }
        Rows rows = new Rows(width, height, depth * channels, interlace == 1);
        Inflater inflater = new Inflater();
        try {
            byte[] out = new byte[8192];
            int at = 8;
            while (true) {
                int length = b.getInt(at);
                String type = text(b, at + 4);
                int end = at + 8 + length;
                if (length < 0 || end < 0 || crc(bytes, at + 4, length + 4) != b.getInt(end)) {
                    return false;
                }
                if (type.equals("IEND")) {
                    return rows.complete();
                }
                if (type.equals("IDAT")) {
                    inflater.setInput(bytes, at + 8, length);
                    for (int n; !rows.complete() && !inflater.finished() && (n = inflater.inflate(out)) > 0; ) {
                        if (!rows.accept(out, n)) {
                            return false;
                        }
                    }
                }
                at = end + 4;
            }
        } finally {
            inflater.end();
        }
    }

    /** Conta as linhas que já saíram do zlib; cada uma começa pelo seu filtro, de 0 a 4. */
    private static final class Rows {
        /** Pares: bytes da linha com o filtro, quantas linhas. */
        private final List<long[]> passes = new ArrayList<>();
        private long left;

        Rows(int width, int height, int bits, boolean interlaced) {
            for (int[] p : interlaced ? ADAM7 : new int[][] {{0, 0, 1, 1}}) {
                long w = (width - p[0] + p[2] - 1L) / p[2];
                long h = (height - p[1] + p[3] - 1L) / p[3];
                if (w > 0 && h > 0) {
                    passes.add(new long[] {(w * bits + 7) / 8 + 1, h});
                }
            }
        }

        boolean complete() {
            return passes.isEmpty();
        }

        boolean accept(byte[] data, int length) {
            for (int i = 0; i < length && !complete(); ) {
                long[] pass = passes.getFirst();
                if (left == 0) {
                    if (data[i] < 0 || data[i] > 4) {
                        return false;
                    }
                    left = pass[0];
                }
                long step = Math.min(left, length - i);
                i += (int) step;
                left -= step;
                if (left == 0 && --pass[1] == 0) {
                    passes.removeFirst();
                }
            }
            return true;
        }
    }

    /** Anda pelos segmentos até o fim declarado: a biblioteca do Java completa com cinza um JPEG cortado e não reclama. */
    private static boolean jpegEnds(byte[] bytes) {
        ByteBuffer b = ByteBuffer.wrap(bytes);
        boolean scanned = false;
        int at = 2;
        while (true) {
            while (b.get(at) != (byte) 0xFF) { // dados comprimidos
                if (!scanned) {
                    return false;
                }
                at++;
            }
            int marker = b.get(at + 1) & 0xFF;
            if (marker == 0xD9) {
                return scanned;
            }
            if (marker == 0xFF) {
                at++;
            } else if (marker == 0 || marker == 1 || marker >= 0xD0 && marker <= 0xD7) {
                at += 2;
            } else {
                scanned |= marker == 0xDA;
                at += 2 + Math.max(2, Short.toUnsignedInt(b.getShort(at + 2)));
            }
        }
    }

    /** Lê tudo e guarda só um pixel a cada 64 × 64. Raster, e não imagem, porque assim CMYK também abre. */
    private static boolean jpegDecodes(byte[] bytes) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName("jpeg").next();
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            reader.setInput(in, true, true);
            ImageReadParam param = reader.getDefaultReadParam();
            param.setSourceSubsampling(SAMPLE, SAMPLE, 0, 0);
            return reader.readRaster(0, param).getWidth() > 0;
        } finally {
            reader.dispose();
        }
    }

    private static boolean webp(byte[] bytes) {
        ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        long end = Integer.toUnsignedLong(b.getInt(4)) + 8;
        if (end > bytes.length) {
            return false;
        }
        boolean drawn = false;
        for (int at = 12; at + 8 <= end; ) {
            long length = Integer.toUnsignedLong(b.getInt(at + 4));
            if (at + 8 + length > end) {
                return false;
            }
            int data = at + 8;
            switch (text(b, at)) {
                case "VP8 " -> {
                    int tag = b.get(data) & 0xFF | (b.getShort(data + 1) & 0xFFFF) << 8;
                    // Quadro inteiro, com a assinatura, e a primeira partição dentro do bloco
                    if ((tag & 1) != 0 || b.get(data + 3) != (byte) 0x9D || b.getShort(data + 4) != 0x2A01 || 10 + (tag >>> 5) > length) {
                        return false;
                    }
                    drawn = true;
                }
                case "VP8L" -> {
                    if (b.get(data) != 0x2F || b.get(data + 4) >>> 5 != 0) {
                        return false;
                    }
                    drawn = true;
                }
                case "ANMF" -> drawn |= length > 16;
                default -> {
                }
            }
            at = (int) (data + length + (length & 1));
        }
        return drawn;
    }

    private static int crc(byte[] bytes, int from, int length) {
        CRC32 crc = new CRC32();
        crc.update(bytes, from, length);
        return (int) crc.getValue();
    }

    private static String text(ByteBuffer b, int at) {
        byte[] four = new byte[4];
        b.get(at, four);
        return new String(four, StandardCharsets.US_ASCII);
    }
}
