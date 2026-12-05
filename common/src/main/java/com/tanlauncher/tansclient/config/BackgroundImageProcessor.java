package com.tanlauncher.tansclient.config;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.Locale;

public final class BackgroundImageProcessor {
    public static final int MAX_WIDTH = 1920;
    public static final int MAX_HEIGHT = 1080;

    public static ImagePixels read(Path path) throws IOException {
        String extension = extension(path);
        if (!extension.equals("png") && !extension.equals("jpg") && !extension.equals("jpeg")) {
            throw new IOException("Choose a PNG or JPG image.");
        }
        try (InputStream input = Files.newInputStream(path);
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new IOException("The selected image could not be opened.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new IOException("The selected image is corrupt or unsupported.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpg") && !format.equals("jpeg")) {
                    throw new IOException("Choose a PNG or JPG image.");
                }
                int sourceWidth = reader.getWidth(0);
                int sourceHeight = reader.getHeight(0);
                if (sourceWidth <= 0 || sourceHeight <= 0
                        || sourceWidth > 100_000 || sourceHeight > 100_000) {
                    throw new IOException("The selected image dimensions are not supported.");
                }
                int sample = Math.max(1, Math.max(
                        ceilDiv(sourceWidth, MAX_WIDTH),
                        ceilDiv(sourceHeight, MAX_HEIGHT)));
                ImageReadParam parameters = reader.getDefaultReadParam();
                if (sample > 1) {
                    parameters.setSourceSubsampling(sample, sample, 0, 0);
                }
                BufferedImage image = reader.read(0, parameters);
                if (image == null) {
                    throw new IOException("The selected image could not be decoded.");
                }
                int width = image.getWidth();
                int height = image.getHeight();
                if (width > MAX_WIDTH || height > MAX_HEIGHT) {
                    throw new IOException("The image decoder did not downscale the selected image.");
                }
                return new ImagePixels(width, height,
                        image.getRGB(0, 0, width, height, null, 0, width));
            } finally {
                reader.dispose();
            }
        }
    }

    public static void writePng(ImagePixels pixels, Path path) throws IOException {
        if (pixels == null || pixels.argb() == null || pixels.width() <= 0 || pixels.height() <= 0
                || pixels.argb().length != (long) pixels.width() * pixels.height()) {
            throw new IOException("The processed image has invalid dimensions.");
        }
        BufferedImage image = new BufferedImage(pixels.width(), pixels.height(), BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, pixels.width(), pixels.height(), pixels.argb(), 0, pixels.width());
        boolean created = false;
        try (OutputStream output = Files.newOutputStream(
                path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            created = true;
            if (!ImageIO.write(image, "png", output)) {
                throw new IOException("PNG image encoding is unavailable.");
            }
        } catch (IOException error) {
            if (created) {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException cleanupError) {
                    error.addSuppressed(cleanupError);
                }
            }
            throw error;
        }
    }

    public static int[] blur(ImagePixels source, int radius) {
        int boundedRadius = Math.max(0, Math.min(30, radius));
        if (boundedRadius == 0) {
            return source.argb();
        }
        int[] current = source.argb().clone();
        int[] temporary = new int[current.length];
        for (int pass = 0; pass < 3; pass++) {
            blurHorizontal(current, temporary, source.width(), source.height(), boundedRadius);
            blurVertical(temporary, current, source.width(), source.height(), boundedRadius);
        }
        return current;
    }

    private static void blurHorizontal(int[] source, int[] target, int width, int height, int radius) {
        int window = radius * 2 + 1;
        for (int y = 0; y < height; y++) {
            int row = y * width;
            int a = 0;
            int r = 0;
            int g = 0;
            int b = 0;
            for (int offset = -radius; offset <= radius; offset++) {
                int pixel = source[row + clamp(offset, 0, width - 1)];
                a += pixel >>> 24;
                r += (pixel >>> 16) & 0xFF;
                g += (pixel >>> 8) & 0xFF;
                b += pixel & 0xFF;
            }
            for (int x = 0; x < width; x++) {
                target[row + x] = pack(a / window, r / window, g / window, b / window);
                int remove = source[row + clamp(x - radius, 0, width - 1)];
                int add = source[row + clamp(x + radius + 1, 0, width - 1)];
                a += (add >>> 24) - (remove >>> 24);
                r += ((add >>> 16) & 0xFF) - ((remove >>> 16) & 0xFF);
                g += ((add >>> 8) & 0xFF) - ((remove >>> 8) & 0xFF);
                b += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static void blurVertical(int[] source, int[] target, int width, int height, int radius) {
        int window = radius * 2 + 1;
        for (int x = 0; x < width; x++) {
            int a = 0;
            int r = 0;
            int g = 0;
            int b = 0;
            for (int offset = -radius; offset <= radius; offset++) {
                int pixel = source[clamp(offset, 0, height - 1) * width + x];
                a += pixel >>> 24;
                r += (pixel >>> 16) & 0xFF;
                g += (pixel >>> 8) & 0xFF;
                b += pixel & 0xFF;
            }
            for (int y = 0; y < height; y++) {
                target[y * width + x] = pack(a / window, r / window, g / window, b / window);
                int remove = source[clamp(y - radius, 0, height - 1) * width + x];
                int add = source[clamp(y + radius + 1, 0, height - 1) * width + x];
                a += (add >>> 24) - (remove >>> 24);
                r += ((add >>> 16) & 0xFF) - ((remove >>> 16) & 0xFF);
                g += ((add >>> 8) & 0xFF) - ((remove >>> 8) & 0xFF);
                b += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static int pack(int alpha, int red, int green, int blue) {
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static int ceilDiv(int value, int divisor) {
        return (value + divisor - 1) / divisor;
    }

    private static String extension(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public record ImagePixels(int width, int height, int[] argb) {}

    private BackgroundImageProcessor() {}
}
