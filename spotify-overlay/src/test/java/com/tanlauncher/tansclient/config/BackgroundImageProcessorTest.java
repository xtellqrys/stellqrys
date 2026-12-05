package com.tanlauncher.tansclient.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackgroundImageProcessorTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void downscalesLargeImagesWithoutChangingTheirAspectRatio() throws IOException {
        Path imagePath = temporaryDirectory.resolve("large.png");
        BufferedImage image = new BufferedImage(3840, 2160, BufferedImage.TYPE_INT_ARGB);
        ImageIO.write(image, "png", imagePath.toFile());

        BackgroundImageProcessor.ImagePixels decoded = BackgroundImageProcessor.read(imagePath);

        assertTrue(decoded.width() <= BackgroundImageProcessor.MAX_WIDTH);
        assertTrue(decoded.height() <= BackgroundImageProcessor.MAX_HEIGHT);
        assertEquals(16.0 / 9.0, decoded.width() / (double) decoded.height(), 0.01);
    }

    @Test
    void appliesBlurOnlyToTheRequestedImagePixels() throws IOException {
        Path imagePath = temporaryDirectory.resolve("contrast.png");
        BufferedImage image = new BufferedImage(7, 7, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(3, 3, 0xFFFFFFFF);
        ImageIO.write(image, "png", imagePath.toFile());
        BackgroundImageProcessor.ImagePixels decoded = BackgroundImageProcessor.read(imagePath);

        int[] unchanged = BackgroundImageProcessor.blur(decoded, 0);
        int[] blurred = BackgroundImageProcessor.blur(decoded, 2);

        assertEquals(0xFFFFFFFF, unchanged[3 * decoded.width() + 3]);
        assertNotEquals(unchanged[3 * decoded.width() + 3], blurred[3 * decoded.width() + 3]);
    }

    @Test
    void rejectsUnsupportedImageTypes() {
        Path imagePath = temporaryDirectory.resolve("background.gif");
        assertThrows(IOException.class, () -> BackgroundImageProcessor.read(imagePath));
    }

    @Test
    void writesProcessedPixelsAsPng() throws IOException {
        Path imagePath = temporaryDirectory.resolve("managed-background.png");
        int[] pixels = {0xFF123456, 0xFFABCDEF};

        BackgroundImageProcessor.writePng(
                new BackgroundImageProcessor.ImagePixels(2, 1, pixels), imagePath);
        BackgroundImageProcessor.ImagePixels decoded = BackgroundImageProcessor.read(imagePath);

        assertEquals(2, decoded.width());
        assertEquals(1, decoded.height());
        assertEquals(0xFF123456, decoded.argb()[0]);
        assertEquals(0xFFABCDEF, decoded.argb()[1]);
    }
}
