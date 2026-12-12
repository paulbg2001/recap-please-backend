package com.recapplease.share;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class PngCheckTest {

    @Test
    void acceptsRealPngs() throws IOException {
        assertThatCode(() -> PngCheck.requirePng(image("png", 1080, 1920))).doesNotThrowAnyException();
        assertThatCode(() -> PngCheck.requirePng(new ClassPathResource("share/default.png").getContentAsByteArray()))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsOtherFormats() throws IOException {
        rejects(new byte[0]);
        rejects("<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8));
        rejects(image("jpg", 20, 20));
        rejects(image("gif", 20, 20));
    }

    @Test
    void rejectsDamagedPngs() throws IOException {
        byte[] png = image("png", 60, 60);
        for (int length = 0; length < png.length; length++) {
            rejects(Arrays.copyOf(png, length));
        }
        byte[] changed = png.clone();
        changed[png.length / 2] ^= 1;
        rejects(changed);
        // Something hidden after the image
        rejects(Arrays.copyOf(png, png.length + 20));
    }

    @Test
    void rejectsHugeImagesAndFiles() throws IOException {
        rejects(image("png", PngCheck.MAX_SIDE + 1, 1));
        assertThatThrownBy(() -> PngCheck.requirePng(new byte[PngCheck.MAX_BYTES + 1]))
                .isInstanceOf(InvalidImageException.class).hasMessageContaining("3 MB");
    }

    private static void rejects(byte[] file) {
        assertThatThrownBy(() -> PngCheck.requirePng(file)).isInstanceOf(InvalidImageException.class)
                .hasMessageContaining("not a valid PNG");
    }

    /** Noise, which compresses badly: about 3 bytes per pixel as PNG. */
    static byte[] image(String format, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        // Only the first rows, so that a full poster stays under the limit
        for (int y = 0; y < Math.min(height, 600); y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }
}
