package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.mixin.SelectWorldScreenAccessor;
import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HtrWorldSelectScreen extends SelectWorldScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static SortMode sortMode = SortMode.LAST_PLAYED;
    private final Screen parent;
    private Button sortButton;

    public HtrWorldSelectScreen(Screen parent) {
        super(parent);
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        int searchWidth = Math.min(200, Math.max(72, this.width - 144));
        int sortWidth = Math.min(112, Math.max(64, this.width - searchWidth - 40));
        int controlsLeft = (this.width - searchWidth - sortWidth - 8) / 2;
        searchBox.setPosition(controlsLeft, 22);
        searchBox.setWidth(searchWidth);
        sortButton = Button.builder(sortLabel(), button -> {
                    sortMode = sortMode.next();
                    button.setMessage(sortLabel());
                    ((SelectWorldScreenAccessor) (Object) this)
                            .htr$getWorldSelectionList().reloadWorldList();
                })
                .bounds(controlsLeft + searchWidth + 8, 22, sortWidth, 20)
                .build();
        addRenderableWidget(sortButton);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        CursorScrollModule module = CursorScrollModule.instance();
        double adjusted = module != null && module.isEnabled()
                ? verticalAmount * module.scrollMultiplier()
                : verticalAmount;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, adjusted);
    }

    public static List<LevelSummary> sortSummaries(List<LevelSummary> summaries) {
        List<LevelSummary> sorted = new ArrayList<>(summaries);
        Map<String, Long> creationTimes = new HashMap<>();
        Comparator<LevelSummary> comparator = switch (sortMode) {
            case LAST_PLAYED -> Comparator.comparingLong(LevelSummary::getLastPlayed).reversed();
            case NAME -> Comparator.comparing(LevelSummary::getLevelName, String.CASE_INSENSITIVE_ORDER);
            case CREATED -> Comparator.comparingLong((LevelSummary summary) ->
                    creationTimes.computeIfAbsent(summary.getLevelId(), ignored -> createdAt(summary))).reversed();
        };
        sorted.sort(comparator.thenComparing(LevelSummary::getLevelId));
        return sorted;
    }

    private static long createdAt(LevelSummary summary) {
        Path worldPath = Minecraft.getInstance().getLevelSource()
                .getBaseDir().resolve(summary.getLevelId());
        try {
            return Files.readAttributes(worldPath, java.nio.file.attribute.BasicFileAttributes.class)
                    .creationTime().toMillis();
        } catch (IOException error) {
            LOGGER.warn("Could not read creation time for world '{}'; placing it last.", summary.getLevelId(), error);
            return Long.MIN_VALUE;
        }
    }

    private Component sortLabel() {
        return UiTheme.text("Sort: " + sortMode.label);
    }

    private enum SortMode {
        LAST_PLAYED("Last played"),
        NAME("Name"),
        CREATED("Created");

        private final String label;

        SortMode(String label) {
            this.label = label;
        }

        private SortMode next() {
            SortMode[] modes = values();
            return modes[(ordinal() + 1) % modes.length];
        }
    }
}
