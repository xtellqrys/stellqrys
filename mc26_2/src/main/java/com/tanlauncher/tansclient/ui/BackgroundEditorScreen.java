package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.config.BackgroundConfig;
import com.tanlauncher.tansclient.util.BackgroundImagePicker;
import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class BackgroundEditorScreen extends MenuScaledScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final int ROW_HEIGHT = 20;

    private final Screen parent;
    private final int requestedPage;
    private final List<String> imageFiles = new ArrayList<>();
    private final List<Button> imageButtons = new ArrayList<>();
    private final List<Button> typeButtons = new ArrayList<>();
    private final List<Button> fitButtons = new ArrayList<>();
    private final List<Button> animationButtons = new ArrayList<>();
    private Button removeImageButton;
    private BackgroundConfig displayedConfig;
    private String folderError = "";
    private int page;
    private int panelLeft;
    private int panelWidth;
    private int previewLeft;
    private int previewTop;
    private int previewWidth;
    private int previewHeight;
    private int imageListLeft;
    private int imageListTop;
    private int imageListWidth;
    private int visibleRows;
    private int blurSliderY;
    private int dimSliderY;
    private int speedSliderY;
    private int sliderLeft;
    private int sliderWidth;
    private SliderTarget sliderTarget = SliderTarget.NONE;

    public BackgroundEditorScreen(Screen parent) {
        this(parent, 0);
    }

    private BackgroundEditorScreen(Screen parent, int page) {
        super(UiTheme.text("HTR Client background"));
        this.parent = parent;
        this.requestedPage = page;
    }

    @Override
    protected void initMenu() {
        page = requestedPage;
        imageFiles.clear();
        imageFiles.addAll(BackgroundManager.imageFiles());
        panelWidth = this.width - 8;
        panelLeft = (this.width - panelWidth) / 2;
        previewLeft = panelLeft + 16;
        previewTop = 116;
        previewWidth = Math.min(190, (panelWidth - 48) / 2);
        previewHeight = 80;
        imageListLeft = previewLeft + previewWidth + 16;
        imageListTop = 106;
        imageListWidth = panelWidth - (imageListLeft - panelLeft) - 16;
        visibleRows = 2;

        addTypeButton(BackgroundConfig.Type.GRADIENT, "GRADIENT", 0);
        addTypeButton(BackgroundConfig.Type.IMAGE, "CUSTOM IMAGE", 1);
        addTypeButton(BackgroundConfig.Type.ANIMATED, "ANIMATED", 2);

        int rowTop = imageListTop + 22;
        int pageSize = visibleRows;
        page = Math.max(0, Math.min(page, Math.max(0, (imageFiles.size() - 1) / pageSize)));
        int pages = Math.max(1, (imageFiles.size() + pageSize - 1) / pageSize);
        if (pages > 1) {
            HtrIconButton previous = new HtrIconButton(
                    imageListLeft + imageListWidth - 44, imageListTop - 2, 16,
                    UiTheme.text("Previous page"), IconTexture.Icon.CHEVRON_LEFT,
                    button -> reopen(page - 1));
            previous.active = page > 0;
            previous.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                    UiTheme.text("Previous page")));
            addRenderableWidget(previous);
            HtrIconButton next = new HtrIconButton(
                    imageListLeft + imageListWidth - 20, imageListTop - 2, 16,
                    UiTheme.text("Next page"), IconTexture.Icon.CHEVRON_RIGHT,
                    button -> reopen(page + 1));
            next.active = page + 1 < pages;
            next.setTooltip(net.minecraft.client.gui.components.Tooltip.create(UiTheme.text("Next page")));
            addRenderableWidget(next);
        }
        for (int row = 0; row < visibleRows; row++) {
            int imageIndex = page * pageSize + row;
            if (imageIndex >= imageFiles.size()) {
                break;
            }
            String imageName = imageFiles.get(imageIndex);
            Button imageButton = Button.builder(UiTheme.text(""), button -> selectImage(imageName))
                    .bounds(imageListLeft, rowTop + row * ROW_HEIGHT, imageListWidth, 18)
                    .build();
            imageButtons.add(addRenderableWidget(imageButton));
        }

        int folderY = rowTop + visibleRows * ROW_HEIGHT + 2;
        int folderButtonWidth = Math.max(1, (imageListWidth - 12) / 3);
        addRenderableWidget(Button.builder(UiTheme.text("Upload"), button -> uploadImage())
                .bounds(imageListLeft, folderY, folderButtonWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Open folder"), button -> openImageFolder())
                .bounds(imageListLeft + folderButtonWidth + 6, folderY,
                        folderButtonWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Refresh"), button -> reopen(page))
                .bounds(imageListLeft + (folderButtonWidth + 6) * 2, folderY,
                        imageListWidth - (folderButtonWidth + 6) * 2, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        removeImageButton = addRenderableWidget(Button.builder(UiTheme.text("Remove image"), button ->
                        removeSelectedImage())
                .bounds(imageListLeft, folderY + 22, imageListWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());

        int controlsY = 210;
        addFitButton(BackgroundConfig.FitMode.COVER, "COVER", 0, controlsY);
        addFitButton(BackgroundConfig.FitMode.CONTAIN, "CONTAIN", 1, controlsY);
        addFitButton(BackgroundConfig.FitMode.STRETCH, "STRETCH", 2, controlsY);
        int animationY = controlsY + 22;
        addAnimationButton(BackgroundConfig.AnimationStyle.ORBS, "ORB GLOW", 0, animationY);
        addAnimationButton(BackgroundConfig.AnimationStyle.PARTICLES, "DRIFTING PARTICLES", 1, animationY);
        addAnimationButton(BackgroundConfig.AnimationStyle.AURORA, "AURORA", 2, animationY);

        sliderLeft = panelLeft + 16;
        sliderWidth = Math.max(1, (panelWidth - 48) / 3);
        blurSliderY = 279;
        dimSliderY = blurSliderY;
        speedSliderY = blurSliderY;
        addRenderableWidget(Button.builder(UiTheme.text("BACK"), button -> onClose())
                .bounds(panelLeft + panelWidth - 76, 16, 60, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build());
        updateImageButtons();
        updateSelectionLabels();
        displayedConfig = BackgroundManager.config();
    }

    private void addTypeButton(BackgroundConfig.Type type, String label, int index) {
        int gap = 4;
        int width = (panelWidth - 32 - gap * 2) / 3;
        int left = panelLeft + 16 + index * (width + gap);
        typeButtons.add(addRenderableWidget(Button.builder(UiTheme.text(label), button -> updateType(type))
                .bounds(left, 84, width, UiButtonRenderer.BUTTON_HEIGHT)
                .build()));
    }

    private void addFitButton(BackgroundConfig.FitMode mode, String label, int index, int y) {
        int gap = 4;
        int width = (panelWidth - 32 - gap * 2) / 3;
        fitButtons.add(addRenderableWidget(Button.builder(UiTheme.text(label), button ->
                        BackgroundManager.update(BackgroundManager.config().withFitMode(mode)))
                .bounds(panelLeft + 16 + index * (width + gap), y, width, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build()));
    }

    private void addAnimationButton(BackgroundConfig.AnimationStyle style, String label, int index, int y) {
        int gap = 4;
        int width = (panelWidth - 32 - gap * 2) / 3;
        animationButtons.add(addRenderableWidget(Button.builder(UiTheme.text(label), button ->
                        BackgroundManager.update(BackgroundManager.config().withAnimationStyle(style)))
                .bounds(panelLeft + 16 + index * (width + gap), y, width, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                .build()));
    }

    private void updateType(BackgroundConfig.Type type) {
        BackgroundConfig current = BackgroundManager.config();
        if (type == BackgroundConfig.Type.IMAGE && current.imageFile().isEmpty()) {
            if (!imageFiles.isEmpty()) {
                BackgroundManager.update(current.withImageFile(imageFiles.get(page * visibleRows)));
            } else {
                folderError = "Add PNG or JPG images to the backgrounds folder first.";
            }
            return;
        }
        BackgroundManager.update(current.withType(type));
    }

    private void updateImageButtons() {
        String selected = BackgroundManager.config().imageFile();
        removeImageButton.active = !selected.isBlank() && imageFiles.contains(selected);
        for (int row = 0; row < imageButtons.size(); row++) {
            String name = imageFiles.get(page * visibleRows + row);
            imageButtons.get(row).setMessage(UiTheme.text(
                    name.equals(selected) ? "[" + name + "]" : name));
        }
    }

    private void removeSelectedImage() {
        String selected = BackgroundManager.config().imageFile();
        if (selected.isBlank() || !imageFiles.contains(selected)) {
            folderError = "Select an image to remove.";
            return;
        }
        try {
            BackgroundManager.removeImage(selected);
            imageFiles.clear();
            imageFiles.addAll(BackgroundManager.imageFiles());
            page = Math.min(page, Math.max(0, (imageFiles.size() - 1) / Math.max(1, visibleRows)));
            folderError = "";
            reopen(page);
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Could not remove the selected HTR background image.", error);
            String message = error.getMessage();
            folderError = message == null || message.isBlank()
                    ? "Could not remove the selected image."
                    : "Could not remove image: " + message;
        }
    }

    private void updateSelectionLabels() {
        BackgroundConfig current = BackgroundManager.config();
        String[] typeLabels = {"GRADIENT", "CUSTOM IMAGE", "ANIMATED"};
        BackgroundConfig.Type[] types = BackgroundConfig.Type.values();
        for (int index = 0; index < typeButtons.size(); index++) {
            typeButtons.get(index).setMessage(UiTheme.text(
                    current.type() == types[index] ? "[" + typeLabels[index] + "]" : typeLabels[index]));
        }
        String[] fitLabels = {"COVER", "CONTAIN", "STRETCH"};
        BackgroundConfig.FitMode[] modes = BackgroundConfig.FitMode.values();
        for (int index = 0; index < fitButtons.size(); index++) {
            fitButtons.get(index).setMessage(UiTheme.text(
                    current.fitMode() == modes[index] ? "[" + fitLabels[index] + "]" : fitLabels[index]));
        }
        String[] animationLabels = {"ORB GLOW", "DRIFTING PARTICLES", "AURORA"};
        BackgroundConfig.AnimationStyle[] styles = BackgroundConfig.AnimationStyle.values();
        for (int index = 0; index < animationButtons.size(); index++) {
            animationButtons.get(index).setMessage(UiTheme.text(
                    current.animationStyle() == styles[index]
                            ? "[" + animationLabels[index] + "]"
                            : animationLabels[index]));
        }
    }

    private void selectImage(String imageName) {
        BackgroundManager.update(BackgroundManager.config().withImageFile(imageName));
        updateImageButtons();
        updateSelectionLabels();
    }

    private void reopen(int targetPage) {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(),
                new BackgroundEditorScreen(parent, targetPage));
    }

    private void openImageFolder() {
        try {
            Files.createDirectories(BackgroundManager.imagesDirectory());
            Util.getPlatform().openFile(BackgroundManager.imagesDirectory().toFile());
            folderError = "";
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Could not open the HTR background image folder.", error);
            folderError = "Could not open the backgrounds folder.";
        }
    }

    private void uploadImage() {
        folderError = "";
        CompletableFuture.supplyAsync(() -> BackgroundImagePicker.chooseImage(
                BackgroundManager.imagesDirectory()
        )).whenComplete((selectedImage, pickerError) -> {
            if (pickerError != null) {
                Minecraft.getInstance().execute(() -> showPickerError(pickerError));
                return;
            }
            if (selectedImage.isEmpty()) {
                return;
            }
            BackgroundManager.importImage(selectedImage.get()).whenComplete((imageName, importError) ->
                    Minecraft.getInstance().execute(() -> {
                        if (importError != null) {
                            Throwable cause = unwrap(importError);
                            LOGGER.error("Could not import the selected HTR background image.", cause);
                            String message = cause.getMessage();
                            folderError = message == null || message.isBlank()
                                    ? "Could not import the selected image."
                                    : "Could not import image: " + message;
                            return;
                        }
                        imageFiles.clear();
                        imageFiles.addAll(BackgroundManager.imageFiles());
                        int imageIndex = imageFiles.indexOf(imageName);
                        page = imageIndex < 0 ? 0 : imageIndex / Math.max(1, visibleRows);
                        BackgroundManager.update(BackgroundManager.config()
                                .withImageFile(imageName)
                                .withType(BackgroundConfig.Type.IMAGE));
                        BackgroundManager.reloadSelectedImage();
                        folderError = "";
                        if (MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) == this) {
                            reopen(page);
                        }
                    }));
        });
    }

    private void showPickerError(Throwable error) {
        Throwable cause = unwrap(error);
        LOGGER.error("Could not open the HTR background image picker.", cause);
        folderError = "Could not open the image picker.";
    }

    private static Throwable unwrap(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    private int sliderLeft(SliderTarget target) {
        int index = switch (target) {
            case BLUR -> 0;
            case DIM -> 1;
            case SPEED -> 2;
            case NONE -> 0;
        };
        return sliderLeft + index * (sliderWidth + 12);
    }

    private void updateSlider(double mouseX, SliderTarget target) {
        double progress = clamp((mouseX - sliderLeft(target)) / sliderWidth, 0.0, 1.0);
        BackgroundConfig current = BackgroundManager.config();
        switch (target) {
            case BLUR -> BackgroundManager.update(current.withBlur((int) Math.round(progress * 30)));
            case DIM -> BackgroundManager.update(current.withDim((int) Math.round(progress * 100)));
            case SPEED -> BackgroundManager.update(current.withSpeedPercent(
                    (int) Math.round(25 + progress * 175)));
            case NONE -> { }
        }
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    @Override
    protected boolean handleMouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && inSlider(event.x(), event.y(), SliderTarget.BLUR, blurSliderY)) {
            sliderTarget = SliderTarget.BLUR;
            updateSlider(event.x(), sliderTarget);
            return true;
        }
        if (event.button() == 0 && inSlider(event.x(), event.y(), SliderTarget.DIM, dimSliderY)) {
            sliderTarget = SliderTarget.DIM;
            updateSlider(event.x(), sliderTarget);
            return true;
        }
        if (event.button() == 0 && inSlider(event.x(), event.y(), SliderTarget.SPEED, speedSliderY)) {
            sliderTarget = SliderTarget.SPEED;
            updateSlider(event.x(), sliderTarget);
            return true;
        }
        return super.handleMouseClicked(event, doubleClick);
    }

    private boolean inSlider(double mouseX, double mouseY, SliderTarget target, int y) {
        int left = sliderLeft(target);
        return mouseX >= left && mouseX <= left + sliderWidth
                && mouseY >= y - 5 && mouseY <= y + 7;
    }

    @Override
    protected boolean handleMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (sliderTarget != SliderTarget.NONE) {
            updateSlider(event.x(), sliderTarget);
            return true;
        }
        return super.handleMouseDragged(event, dragX, dragY);
    }

    @Override
    protected boolean handleMouseReleased(MouseButtonEvent event) {
        if (sliderTarget != SliderTarget.NONE) {
            sliderTarget = SliderTarget.NONE;
            return true;
        }
        return super.handleMouseReleased(event);
    }

    @Override
    public void extractBackground(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float delta
    ) {
        prepareMenuBackground(graphics);
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float delta
    ) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "TITLE / LOADING BACKGROUND", "ANIMATED BACKDROP AND IMAGE LIBRARY");

        BackgroundConfig current = BackgroundManager.config();
        if (!current.equals(displayedConfig)) {
            updateSelectionLabels();
            updateImageButtons();
            displayedConfig = current;
        }
        UiShape.rounded(graphics, previewLeft - 2, previewTop - 2,
                previewLeft + previewWidth + 2, previewTop + previewHeight + 2,
                UiTheme.BORDER, UiTheme.RADIUS_SMALL);
        BackgroundManager.renderPreview(graphics, previewLeft, previewTop, previewWidth, previewHeight);
        graphics.text(this.font, UiTheme.text("LIVE PREVIEW"), previewLeft, previewTop - 12,
                UiTheme.TEXT_MUTED);

        graphics.text(this.font, UiTheme.text("IMAGE LIBRARY"), imageListLeft, imageListTop,
                UiTheme.TEXT_MUTED);
        if (imageFiles.isEmpty()) {
            graphics.text(this.font, UiTheme.text("Upload an image or add one to:"), imageListLeft,
                    imageListTop + 28, UiTheme.TEXT_SECONDARY);
            graphics.text(this.font, UiTheme.text("config/tansclient/backgrounds/"), imageListLeft,
                    imageListTop + 43, UiTheme.TEXT_SECONDARY);
        } else {
            int pages = Math.max(1, (imageFiles.size() + visibleRows - 1) / visibleRows);
            graphics.text(this.font, UiTheme.text((page + 1) + " / " + pages),
                    imageListLeft + imageListWidth - 68, imageListTop, UiTheme.TEXT_MUTED);
        }

        drawSlider(graphics, "BLUR", sliderLeft(SliderTarget.BLUR), blurSliderY, current.blur() / 30.0,
                current.blur() + " px");
        drawSlider(graphics, "DIM", sliderLeft(SliderTarget.DIM), dimSliderY, current.dim() / 100.0,
                current.dim() + "%");
        drawSlider(graphics, "ANIMATION SPEED", sliderLeft(SliderTarget.SPEED), speedSliderY,
                (current.speedPercent() - 25) / 175.0,
                String.format(java.util.Locale.ROOT, "%.2fx", current.speedPercent() / 100.0));

        String status = !folderError.isBlank() ? folderError : BackgroundManager.status();
        if (!status.isBlank()) {
            List<String> statusLines = UiText.wrap(this.font, status, previewWidth, 2);
            for (int index = 0; index < statusLines.size(); index++) {
                graphics.text(this.font, UiTheme.text(statusLines.get(index)),
                        previewLeft, previewTop + previewHeight + 10 + index * this.font.lineHeight,
                        status.startsWith("Could not") || status.startsWith("Image unavailable")
                                ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY);
            }
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    private void drawSlider(
            GuiGraphicsExtractor graphics,
            String label,
            int left,
            int y,
            double progress,
            String value
    ) {
        graphics.text(this.font, UiTheme.text(label), left, y - 13, UiTheme.TEXT_SECONDARY);
        graphics.text(this.font, UiTheme.text(value),
                left + sliderWidth - this.font.width(value), y - 13, UiTheme.TEXT);
        UiShape.rounded(graphics, left, y, left + sliderWidth, y + 5,
                UiTheme.CARD, UiTheme.RADIUS_SMALL);
        int fillWidth = (int) Math.round(sliderWidth * progress);
        if (fillWidth > 0) {
            UiShape.rounded(graphics, left, y, left + fillWidth, y + 5,
                    UiTheme.ACCENT, UiTheme.RADIUS_SMALL);
        }
        int marker = left + (int) Math.round(sliderWidth * progress);
        UiShape.rounded(graphics, marker - 3, y - 2, marker + 4, y + 8,
                UiTheme.TEXT, UiTheme.RADIUS_SMALL);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private enum SliderTarget {
        NONE,
        BLUR,
        DIM,
        SPEED
    }
}
