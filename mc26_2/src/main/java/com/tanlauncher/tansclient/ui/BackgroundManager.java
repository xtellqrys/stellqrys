package com.tanlauncher.tansclient.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.tanlauncher.tansclient.config.BackgroundConfig;
import com.tanlauncher.tansclient.config.BackgroundImageProcessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class BackgroundManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Identifier IMAGE_TEXTURE =
            Identifier.fromNamespaceAndPath("tansclient", "background/current");
    private static final long IMAGE_DEBOUNCE_MILLIS = 350;
    private static final long GRADIENT_LOOP_NANOS = 16_000_000_000L;
    private static final double GRADIENT_RADIANS_PER_NANO = Math.PI * 2.0 / GRADIENT_LOOP_NANOS;
    private static final double GRADIENT_X_FREQUENCY = 0.004;
    private static final double GRADIENT_Y_FREQUENCY = 0.0025;
    private static final double GRADIENT_X_AMPLITUDE = 0.34;
    private static final double GRADIENT_Y_AMPLITUDE = 0.16;
    private static final int GRADIENT_STRIP_WIDTH = 6;
    private static final int PARTICLE_COUNT = 56;
    private static final float[] PARTICLE_X = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_Y = new float[PARTICLE_COUNT];
    private static final float[] PARTICLE_PHASE = new float[PARTICLE_COUNT];
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "HTR background image processor");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile BackgroundConfig config = BackgroundConfig.defaults();
    private static volatile String status = "";
    private static volatile String loadedKey = "";
    private static volatile String pendingKey = "";
    private static volatile String failedKey = "";
    private static volatile long requestId;
    private static Path configPath;
    private static Path imagesDirectory;
    private static ScheduledFuture<?> pendingLoad;
    private static ScheduledFuture<?> pendingSave;
    private static int imageWidth;
    private static int imageHeight;
    private static boolean initialized;

    static {
        for (int index = 0; index < PARTICLE_COUNT; index++) {
            PARTICLE_X[index] = fract((index + 0.5F) * 0.61803398875F);
            PARTICLE_Y[index] = fract((index + 0.5F) * 0.75487766625F);
            PARTICLE_PHASE[index] = fract((index + 0.5F) * 0.56984029099F);
        }
    }

    public static synchronized void initialize(Path clientConfigDirectory) {
        if (initialized) {
            return;
        }
        initialized = true;
        configPath = clientConfigDirectory.resolve("background.json");
        imagesDirectory = clientConfigDirectory.resolve("backgrounds");
        try {
            Files.createDirectories(imagesDirectory);
        } catch (IOException error) {
            LOGGER.error("Could not create the HTR background image folder.", error);
            status = "Could not create the backgrounds folder.";
        }
        config = BackgroundConfig.load(configPath, LOGGER);
        if (config.type() == BackgroundConfig.Type.IMAGE) {
            scheduleImageLoad(0);
        }
    }

    public static BackgroundConfig config() {
        return config;
    }

    public static synchronized void update(BackgroundConfig next) {
        config = next;
        scheduleSave();
        String key = imageKey(next);
        if (next.type() == BackgroundConfig.Type.IMAGE
                && !isImageLoaded(next)
                && !key.equals(pendingKey)
                && !key.equals(failedKey)) {
            scheduleImageLoad(IMAGE_DEBOUNCE_MILLIS);
        } else if (next.type() != BackgroundConfig.Type.IMAGE) {
            requestId++;
            if (pendingLoad != null) {
                pendingLoad.cancel(false);
            }
            pendingKey = "";
            failedKey = "";
            status = "";
        }
    }

    public static synchronized void reloadSelectedImage() {
        if (config.type() == BackgroundConfig.Type.IMAGE && !config.imageFile().isEmpty()) {
            scheduleImageLoad(0);
        }
    }

    public static Path imagesDirectory() {
        return imagesDirectory;
    }

    public static synchronized void removeImage(String fileName) throws IOException {
        Path directory = imagesDirectory;
        if (directory == null) {
            throw new IOException("The HTR background image folder is not ready.");
        }
        if (fileName == null || fileName.isBlank()
                || fileName.contains("/") || fileName.contains("\\")
                || !isSupportedFile(fileName)) {
            throw new IOException("Select a valid PNG or JPG image to remove.");
        }
        Path normalizedDirectory = directory.toAbsolutePath().normalize();
        Path image = normalizedDirectory.resolve(fileName).normalize();
        if (!image.startsWith(normalizedDirectory)) {
            throw new IOException("The selected image is outside the backgrounds folder.");
        }
        Files.delete(image);
        if (config.imageFile().equals(fileName)) {
            update(config.withoutImage());
            Minecraft client = Minecraft.getInstance();
            Runnable releaseTexture = () -> {
                client.getTextureManager().release(IMAGE_TEXTURE);
                imageWidth = 0;
                imageHeight = 0;
                loadedKey = "";
            };
            if (client.isSameThread()) {
                releaseTexture.run();
            } else {
                client.execute(releaseTexture);
            }
        }
    }

    public static CompletableFuture<String> importImage(Path source) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path directory = imagesDirectory;
                if (directory == null) {
                    throw new IOException("The HTR background image folder is not ready.");
                }
                Files.createDirectories(directory);
                BackgroundImageProcessor.ImagePixels pixels = BackgroundImageProcessor.read(source);
                String sourceName = source.getFileName().toString();
                int extension = sourceName.lastIndexOf('.');
                String baseName = extension > 0 ? sourceName.substring(0, extension) : sourceName;
                if (baseName.isBlank()) {
                    baseName = "background";
                }
                if (baseName.length() > 100) {
                    baseName = baseName.substring(0, 100);
                }
                for (int suffix = 0; suffix < 10_000; suffix++) {
                    String imageName = baseName + (suffix == 0 ? "" : " (" + suffix + ")") + ".png";
                    try {
                        BackgroundImageProcessor.writePng(pixels, directory.resolve(imageName));
                        return imageName;
                    } catch (FileAlreadyExistsException ignored) {
                        // Keep the existing image and try a unique managed filename.
                    }
                }
                throw new IOException("Could not choose a unique name for the imported image.");
            } catch (IOException error) {
                throw new CompletionException(error);
            }
        }, WORKER);
    }

    public static String status() {
        return status;
    }

    public static List<String> imageFiles() {
        Path directory = imagesDirectory;
        if (directory == null) {
            return List.of();
        }
        try (var files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(BackgroundManager::isSupportedFile)
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException error) {
            LOGGER.warn("Could not list HTR background images.", error);
            status = "Could not list images in the backgrounds folder.";
            return List.of();
        }
    }

    public static boolean isBaseLoadingScreen(Screen screen) {
        return screen instanceof ConnectScreen
                || screen instanceof DisconnectedScreen
                || screen instanceof ProgressScreen;
    }

    public static void renderTitleBackground(
            GuiGraphicsExtractor graphics,
            int width,
            int height
    ) {
        render(graphics, 0, 0, width, height);
    }

    public static void renderForScreen(
            GuiGraphicsExtractor graphics,
            Screen screen,
            int width,
            int height
    ) {
        if (isBaseLoadingScreen(screen)) {
            render(graphics, 0, 0, width, height);
        }
    }

    public static void renderLoadingBackground(
            GuiGraphicsExtractor graphics,
            int width,
            int height
    ) {
        render(graphics, 0, 0, width, height);
    }

    public static void renderPreview(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height
    ) {
        render(graphics, left, top, width, height);
    }

    private static void render(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height
    ) {
        if (width <= 0 || height <= 0) {
            return;
        }
        BackgroundConfig current = config;
        if (current.type() == BackgroundConfig.Type.IMAGE && isImageLoaded(current)) {
            renderImage(graphics, left, top, width, height, current.fitMode());
        } else if (current.type() == BackgroundConfig.Type.ANIMATED) {
            renderAnimated(graphics, left, top, width, height, current);
        } else {
            renderGradient(graphics, left, top, width, height);
        }
        if (current.dim() > 0) {
            graphics.fill(left, top, left + width, top + height,
                    UiTheme.withAlpha(0xFF000000, Math.round(current.dim() * 2.55F)));
        }
    }

    private static void renderImage(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            BackgroundConfig.FitMode fitMode
    ) {
        int sourceLeft = 0;
        int sourceTop = 0;
        int sourceWidth = imageWidth;
        int sourceHeight = imageHeight;
        int drawLeft = left;
        int drawTop = top;
        int drawWidth = width;
        int drawHeight = height;
        if (fitMode == BackgroundConfig.FitMode.COVER) {
            double targetAspect = width / (double) height;
            double imageAspect = imageWidth / (double) imageHeight;
            if (imageAspect > targetAspect) {
                sourceWidth = Math.max(1, (int) Math.round(imageHeight * targetAspect));
                sourceLeft = (imageWidth - sourceWidth) / 2;
            } else {
                sourceHeight = Math.max(1, (int) Math.round(imageWidth / targetAspect));
                sourceTop = (imageHeight - sourceHeight) / 2;
            }
        } else if (fitMode == BackgroundConfig.FitMode.CONTAIN) {
            graphics.fill(left, top, left + width, top + height, UiTheme.BG);
            double scale = Math.min(width / (double) imageWidth, height / (double) imageHeight);
            drawWidth = Math.max(1, (int) Math.round(imageWidth * scale));
            drawHeight = Math.max(1, (int) Math.round(imageHeight * scale));
            drawLeft += (width - drawWidth) / 2;
            drawTop += (height - drawHeight) / 2;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, IMAGE_TEXTURE,
                drawLeft, drawTop, drawWidth, drawHeight,
                sourceLeft, sourceTop, sourceWidth, sourceHeight, imageWidth, imageHeight);
    }

    private static void renderGradient(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height
    ) {
        long loopPosition = Math.floorMod(System.nanoTime(), GRADIENT_LOOP_NANOS);
        double phase = loopPosition * GRADIENT_RADIANS_PER_NANO;
        double centeredHeight = height / 2.0;
        double topWave = Math.sin(-centeredHeight * GRADIENT_Y_FREQUENCY - phase);
        double bottomWave = Math.sin(centeredHeight * GRADIENT_Y_FREQUENCY - phase);
        for (int x = left; x < left + width; x += GRADIENT_STRIP_WIDTH) {
            int right = Math.min(left + width, x + GRADIENT_STRIP_WIDTH);
            double centeredX = x + (right - x) / 2.0 - (left + width / 2.0);
            double horizontalWave = Math.sin(centeredX * GRADIENT_X_FREQUENCY + phase);
            double topPosition = 0.5 + GRADIENT_X_AMPLITUDE * horizontalWave
                    + GRADIENT_Y_AMPLITUDE * topWave;
            double bottomPosition = 0.5 + GRADIENT_X_AMPLITUDE * horizontalWave
                    + GRADIENT_Y_AMPLITUDE * bottomWave;
            graphics.fillGradient(x, top, right, top + height,
                    sampleGradient(topPosition), sampleGradient(bottomPosition));
        }
    }

    private static void renderAnimated(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            BackgroundConfig current
    ) {
        renderGradient(graphics, left, top, width, height);
        if (UiTheme.REDUCE_MOTION) {
            return;
        }
        double seconds = System.nanoTime() / 1_000_000_000.0 * current.speedPercent() / 100.0;
        switch (current.animationStyle()) {
            case ORBS -> {
                drawOrb(graphics, left + (int) (width * (0.25 + 0.12 * Math.sin(seconds * 0.18))),
                        top + (int) (height * (0.28 + 0.16 * Math.cos(seconds * 0.14))),
                        Math.max(28, Math.min(width, height) / 3), UiTheme.ACCENT, 54);
                drawOrb(graphics, left + (int) (width * (0.72 + 0.10 * Math.cos(seconds * 0.12))),
                        top + (int) (height * (0.68 + 0.12 * Math.sin(seconds * 0.16))),
                        Math.max(24, Math.min(width, height) / 4), UiTheme.GRADIENT_END, 64);
                drawOrb(graphics, left + (int) (width * (0.58 + 0.08 * Math.sin(seconds * 0.10))),
                        top + (int) (height * (0.22 + 0.10 * Math.cos(seconds * 0.13))),
                        Math.max(20, Math.min(width, height) / 5), UiTheme.GRADIENT_MIDDLE, 46);
            }
            case PARTICLES -> drawParticles(graphics, left, top, width, height, seconds);
            case AURORA -> drawAurora(graphics, left, top, width, height, seconds);
        }
    }

    private static void drawOrb(
            GuiGraphicsExtractor graphics,
            int centerX,
            int centerY,
            int diameter,
            int color,
            int alpha
    ) {
        int radius = diameter / 2;
        int slices = 28;
        for (int slice = 0; slice < slices; slice++) {
            double normalizedX = (slice + 0.5) / slices * 2.0 - 1.0;
            double edge = Math.sqrt(Math.max(0.0, 1.0 - normalizedX * normalizedX));
            int halfHeight = Math.max(1, (int) (radius * edge));
            int sliceLeft = centerX - radius + diameter * slice / slices;
            int sliceRight = centerX - radius + diameter * (slice + 1) / slices;
            int sliceAlpha = (int) (alpha * edge * edge);
            if (sliceRight > sliceLeft && sliceAlpha > 0) {
                graphics.fillGradient(sliceLeft, centerY - halfHeight, sliceRight, centerY + halfHeight,
                        UiTheme.withAlpha(color, sliceAlpha / 2),
                        UiTheme.withAlpha(color, sliceAlpha));
            }
        }
    }

    private static void drawParticles(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            double seconds
    ) {
        double speed = config.speedPercent() / 100.0;
        for (int index = 0; index < PARTICLE_COUNT; index++) {
            double y = fract(PARTICLE_Y[index] + seconds * speed * (0.008 + PARTICLE_PHASE[index] * 0.012));
            double x = fract(PARTICLE_X[index] + Math.sin(seconds * 0.12 + PARTICLE_PHASE[index] * 6.28) * 0.012);
            int px = left + (int) (x * width);
            int py = top + (int) (y * height);
            int size = 1 + (index % 3 == 0 ? 1 : 0);
            int alpha = 55 + (int) (45 * (0.5 + 0.5 * Math.sin(seconds + PARTICLE_PHASE[index] * 6.28)));
            graphics.fill(px, py, px + size, py + size, UiTheme.withAlpha(UiTheme.ACCENT, alpha));
        }
    }

    private static void drawAurora(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            double seconds
    ) {
        int slices = 36;
        for (int slice = 0; slice < slices; slice++) {
            double x = (slice + 0.5) / slices;
            double wave = Math.sin(x * 7.0 + seconds * 0.12) * 0.07
                    + Math.sin(x * 3.0 - seconds * 0.08) * 0.045;
            int bandTop = top + (int) (height * (0.20 + wave));
            int bandBottom = top + (int) (height * (0.58 + wave));
            int bandLeft = left + width * slice / slices;
            int bandRight = left + width * (slice + 1) / slices;
            int color = (slice & 1) == 0 ? UiTheme.ACCENT : UiTheme.GRADIENT_MIDDLE;
            graphics.fillGradient(bandLeft, bandTop, bandRight, bandBottom,
                    UiTheme.withAlpha(color, 12), UiTheme.withAlpha(color, 90));
        }
    }

    private static int sampleGradient(double position) {
        double bounded = Math.max(0.0, Math.min(1.0, position));
        if (bounded < 0.5) {
            return blendColors(UiTheme.GRADIENT_START, UiTheme.GRADIENT_MIDDLE, bounded * 2.0);
        }
        return blendColors(UiTheme.GRADIENT_MIDDLE, UiTheme.GRADIENT_END,
                (bounded - 0.5) * 2.0);
    }

    private static int blendColors(int first, int second, double amount) {
        int red = blendChannel((first >>> 16) & 0xFF, (second >>> 16) & 0xFF, amount);
        int green = blendChannel((first >>> 8) & 0xFF, (second >>> 8) & 0xFF, amount);
        int blue = blendChannel(first & 0xFF, second & 0xFF, amount);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int blendChannel(int first, int second, double amount) {
        return (int) Math.round(first + (second - first) * amount);
    }

    private static boolean isImageLoaded(BackgroundConfig current) {
        return current.type() == BackgroundConfig.Type.IMAGE
                && loadedKey.equals(imageKey(current))
                && imageWidth > 0
                && imageHeight > 0;
    }

    private static String imageKey(BackgroundConfig current) {
        return current.imageFile() + "#" + current.blur();
    }

    private static synchronized void scheduleImageLoad(long delayMillis) {
        BackgroundConfig requested = config;
        if (imagesDirectory == null || requested.imageFile().isEmpty()) {
            return;
        }
        long currentRequest = ++requestId;
        String key = imageKey(requested);
        pendingKey = key;
        failedKey = "";
        status = "Applying image settings...";
        if (pendingLoad != null) {
            pendingLoad.cancel(false);
        }
        pendingLoad = WORKER.schedule(
                () -> loadImage(currentRequest, key, requested),
                delayMillis,
                TimeUnit.MILLISECONDS);
    }

    private static void loadImage(long currentRequest, String key, BackgroundConfig requested) {
        Path imagePath = imagesDirectory.resolve(requested.imageFile()).normalize();
        try {
            if (!imagePath.startsWith(imagesDirectory) || !Files.isRegularFile(imagePath)) {
                throw new IOException("The selected background image is missing.");
            }
            BackgroundImageProcessor.ImagePixels source = BackgroundImageProcessor.read(imagePath);
            int[] processed = BackgroundImageProcessor.blur(source, requested.blur());
            NativeImage nativeImage = new NativeImage(source.width(), source.height(), true);
            try {
                for (int y = 0; y < source.height(); y++) {
                    for (int x = 0; x < source.width(); x++) {
                        nativeImage.setPixel(x, y, processed[y * source.width() + x]);
                    }
                }
            } catch (RuntimeException error) {
                nativeImage.close();
                throw error;
            }
            Minecraft client = Minecraft.getInstance();
            client.execute(() -> uploadImage(client, currentRequest, key, source.width(), source.height(), nativeImage));
        } catch (IOException | RuntimeException error) {
            Minecraft.getInstance().execute(() -> imageLoadFailed(currentRequest, key, error));
        }
    }

    private static synchronized void uploadImage(
            Minecraft client,
            long currentRequest,
            String key,
            int width,
            int height,
            NativeImage image
    ) {
        if (currentRequest != requestId || !key.equals(imageKey(config))) {
            image.close();
            return;
        }
        try {
            client.getTextureManager().release(IMAGE_TEXTURE);
            client.getTextureManager().register(IMAGE_TEXTURE,
                    new DynamicTexture(() -> "HTR client background", image));
            imageWidth = width;
            imageHeight = height;
            loadedKey = key;
            pendingKey = "";
            failedKey = "";
            status = "";
        } catch (RuntimeException error) {
            image.close();
            imageLoadFailed(currentRequest, key, error);
        }
    }

    private static synchronized void imageLoadFailed(long currentRequest, String key, Throwable error) {
        if (currentRequest != requestId || !key.equals(imageKey(config))) {
            return;
        }
        pendingKey = "";
        failedKey = key;
        Minecraft.getInstance().getTextureManager().release(IMAGE_TEXTURE);
        imageWidth = 0;
        imageHeight = 0;
        loadedKey = "";
        status = "Image unavailable; using the gradient.";
        LOGGER.warn("Could not load HTR background image {}; using the gradient.", config.imageFile(), error);
    }

    private static synchronized void scheduleSave() {
        if (configPath == null) {
            return;
        }
        if (pendingSave != null) {
            pendingSave.cancel(false);
        }
        BackgroundConfig snapshot = config;
        pendingSave = WORKER.schedule(() -> save(snapshot), IMAGE_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS);
    }

    private static void save(BackgroundConfig snapshot) {
        try {
            snapshot.save(configPath);
        } catch (IOException error) {
            LOGGER.error("Could not save HTR background settings.", error);
            status = "Could not save background settings.";
        }
    }

    public static synchronized void close() {
        requestId++;
        pendingKey = "";
        if (pendingLoad != null) {
            pendingLoad.cancel(false);
        }
        if (pendingSave != null) {
            pendingSave.cancel(false);
        }
        try {
            if (configPath != null) {
                config.save(configPath);
            }
        } catch (IOException error) {
            LOGGER.error("Could not save HTR background settings during shutdown.", error);
        }
        Minecraft client = Minecraft.getInstance();
        Runnable releaseTexture = () -> client.getTextureManager().release(IMAGE_TEXTURE);
        if (client.isSameThread()) {
            releaseTexture.run();
        } else {
            client.execute(releaseTexture);
        }
        imageWidth = 0;
        imageHeight = 0;
        loadedKey = "";
    }

    private static boolean isSupportedFile(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    private static float fract(float value) {
        return value - (float) Math.floor(value);
    }

    private static double fract(double value) {
        return value - Math.floor(value);
    }

    private BackgroundManager() {}
}
