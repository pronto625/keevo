package com.keevo.invoicing.invoice.adapter.out.pdf;

import com.keevo.shared.capability.business.CompanyIdentity.Logo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LogoWatermark — faded company logo of the A4 documents (P10)")
class LogoWatermarkTest {

    @BeforeEach
    void clear() {
        LogoWatermark.clearCache();
    }

    @Test
    @DisplayName("opaque pixels become ≈ 8 % alpha, transparent ones stay transparent, colours kept")
    void alpha() throws IOException {
        BufferedImage img = new BufferedImage(100, 50, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(200, 30, 40));
        g.fillRect(0, 0, 50, 50); // left half opaque, right half transparent
        g.dispose();
        BufferedImage faded = decode(LogoWatermark.dataUri(png(img, "png")));
        assertThat(faded.getWidth()).isEqualTo(100);
        assertThat(faded.getHeight()).isEqualTo(50);
        int opaque = faded.getRGB(10, 10);
        assertThat(opaque >>> 24).isEqualTo(Math.round(255 * LogoWatermark.OPACITY));
        assertThat((opaque >> 16) & 0xFF).isEqualTo(200);
        assertThat(faded.getRGB(90, 10) >>> 24).isZero();
    }

    @Test
    @DisplayName("a JPEG (no alpha) is faded too")
    void jpeg() throws IOException {
        BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        BufferedImage faded = decode(LogoWatermark.dataUri(png(img, "jpg")));
        assertThat(faded.getRGB(20, 20) >>> 24).isEqualTo(Math.round(255 * LogoWatermark.OPACITY));
    }

    @Test
    @DisplayName("a large logo is shrunk to 600 px on its longest side, aspect kept; a small one is not enlarged")
    void downscale() throws IOException {
        BufferedImage big = decode(LogoWatermark.dataUri(png(new BufferedImage(3000, 1000,
                BufferedImage.TYPE_INT_RGB), "png")));
        assertThat(big.getWidth()).isEqualTo(LogoWatermark.MAX_SIDE_PX);
        assertThat(big.getHeight()).isEqualTo(200);
        BufferedImage tall = decode(LogoWatermark.dataUri(png(new BufferedImage(600, 2400,
                BufferedImage.TYPE_INT_RGB), "png")));
        assertThat(tall.getHeight()).isEqualTo(LogoWatermark.MAX_SIDE_PX);
        assertThat(tall.getWidth()).isEqualTo(150);
    }

    @Test
    @DisplayName("no logo or undecodable bytes → null (the PDF is printed without watermark)")
    void undecodable() {
        assertThat(LogoWatermark.dataUri(null)).isNull();
        assertThat(LogoWatermark.dataUri(new Logo(new byte[0], "image/png"))).isNull();
        assertThat(LogoWatermark.dataUri(new Logo("pas une image".getBytes(), "image/png"))).isNull();
        assertThat(LogoWatermark.dataUri(new Logo("pas une image".getBytes(), "image/png"))).isNull();
        assertThat(LogoWatermark.cacheSize()).isEqualTo(1); // the failure is remembered: decoded (and logged) once
    }

    @Test
    @DisplayName("memo keyed by the logo bytes: same logo → same result without re-encoding; bounded by the size kept")
    void cache() throws IOException {
        Logo logo = png(new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB), "png");
        String first = LogoWatermark.dataUri(logo);
        Logo sameBytes = new Logo(logo.content().clone(), "image/png");
        assertThat(LogoWatermark.dataUri(sameBytes)).isSameAs(first);
        // noisy 600 px logos (≈ 2 MB of data URI each): 8 of them cannot all stay under ≈ 8 MB
        java.util.Random random = new java.util.Random(7);
        for (int n = 0; n < 8; n++) {
            BufferedImage noise = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 600; y++) {
                for (int x = 0; x < 600; x++) noise.setRGB(x, y, random.nextInt());
            }
            assertThat(LogoWatermark.dataUri(png(noise, "png"))).isNotNull();
        }
        assertThat(LogoWatermark.cacheWeight()).isLessThanOrEqualTo(LogoWatermark.CACHE_MAX_WEIGHT);
        assertThat(LogoWatermark.cacheSize()).isLessThan(9);
    }

    static Logo png(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return new Logo(out.toByteArray(), "jpg".equals(format) ? "image/jpeg" : "image/png");
    }

    private static BufferedImage decode(String dataUri) throws IOException {
        assertThat(dataUri).startsWith("data:image/png;base64,");
        byte[] bytes = Base64.getDecoder().decode(dataUri.substring("data:image/png;base64,".length()));
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }
}
