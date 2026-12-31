package com.tebm.v3.asset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class ImageHeaderTests {

    @ParameterizedTest
    @CsvSource({"png,image/png", "jpg,image/jpeg"})
    void readsWhatTheJavaLibraryWrites(String format, String type) throws IOException {
        assertThat(ImageHeader.read(image(format, 321, 45))).contains(new ImageHeader(type, 321, 45));
    }

    /** Cabeçalhos dos três formatos de WebP. */
    @ParameterizedTest
    @CsvSource({
            "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAgA0JaQAA3AA/vuUAAA=, 1, 1",
            "UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==, 1, 1",
            "UklGRhYAAABXRUJQVlA4WAoAAAAQAAAAPwEA7wAA, 320, 240"})
    void readsWebp(String base64, int width, int height) {
        assertThat(ImageHeader.read(Base64.getDecoder().decode(base64))).contains(new ImageHeader("image/webp", width, height));
    }

    @Test
    void refusesWhatIsNotAWholeHeader() throws IOException {
        assertThat(ImageHeader.read(new byte[0])).isEmpty();
        assertThat(ImageHeader.read("<svg onload=alert(1)>".getBytes())).isEmpty();
        assertThat(ImageHeader.read(HexFormat.of().parseHex("ffd8ffe0"))).isEmpty();
        for (String format : new String[] {"png", "jpg"}) {
            assertThat(ImageHeader.read(Arrays.copyOf(image(format, 10, 10), 18))).as(format).isEmpty();
        }
    }

    /** 33 bytes que pediriam 16 GB para abrir. */
    @Test
    void seesTheDeclaredSizeOfABomb() {
        assertThat(ImageHeader.read(HexFormat.of().parseHex("89504e470d0a1a0a0000000d494844520000ffff0000ffff080600000000000000")))
                .contains(new ImageHeader("image/png", 65535, 65535));
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }
}
