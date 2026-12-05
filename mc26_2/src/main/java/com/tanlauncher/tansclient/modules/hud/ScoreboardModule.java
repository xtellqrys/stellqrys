package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public final class ScoreboardModule extends HudModule {
    private static ScoreboardModule instance;

    private final BooleanSetting hideNumbers = addSetting(
            new BooleanSetting("hide-numbers", "Hide numbers", "", false)
    );
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));
    private final NumberSetting scoreboardScale = addSetting(
            new NumberSetting("scale", "Scoreboard scale", "", 1.0, 0.5, 2.0, 0.1)
    );
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text-shadow", "Text shadow", "", true)
    );
    private final ColorSetting textColor = addSetting(
            new ColorSetting("text-color", "Text color", "", 0xFFF0F0F2)
    );
    private final List<ScoreLine> lines = new ArrayList<>();
    private String title = "";
    private int cachedWidth = 100;
    private long nextUpdateAt;

    public ScoreboardModule() {
        super("scoreboard", "Scoreboard", "Restyles the vanilla sidebar scoreboard.", false);
        setAnchor(Anchor.TOP_RIGHT);
        instance = this;
    }

    public static ScoreboardModule instance() {
        return instance;
    }

    public void renderSidebar(Minecraft client, GuiGraphicsExtractor graphics) {
        updateLines(client);
        if (lines.isEmpty() && title.isBlank()) {
            return;
        }

        ClientPreferences preferences = TansClient.preferences();
        float globalScale = HudModule.apparentScale(
                client, preferences.globalHudScale().value().floatValue());
        float effectiveScale = scale() * scoreboardScale.value().floatValue() * globalScale;
        graphics.pose().pushMatrix();
        try {
            int width = Math.max(100, cachedWidth + 16);
            int height = (lines.size() + 1) * (client.font.lineHeight + 2) + 10;
            int screenWidth = graphics.guiWidth();
            int screenHeight = graphics.guiHeight();
            int elementWidth = (int) Math.ceil(width * effectiveScale);
            int elementHeight = (int) Math.ceil(height * effectiveScale);
            int x = screenXForSize(client, elementWidth, globalScale);
            int y = screenYForSize(client, elementHeight, globalScale);
            graphics.pose().translate(x, y);
            graphics.pose().scale(effectiveScale, effectiveScale);
            if (backgroundStyle() == BackgroundStyle.SOLID) {
                HudDrawing.solidBackground(this, graphics, width, height);
            } else {
                HudDrawing.background(this, graphics, width, height, background.value());
            }
            HudDrawing.drawCenteredText(this, client, graphics, title, width / 2, 4, textColor.value());
            int rowY = client.font.lineHeight + 7;
            for (ScoreLine line : lines) {
                HudDrawing.drawText(this, client, graphics, line.text, 8, rowY,
                        textColor.value(), textShadow.value());
                rowY += client.font.lineHeight + 2;
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateLines(client);
        return Math.max(100, cachedWidth + 16);
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateLines(client);
        return (lines.size() + 1) * (client.font.lineHeight + 2) + 10;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateLines(client);
        HudDrawing.drawText(this, client, graphics, "Scoreboard preview", 4, 4,
                textColor.value(), textShadow.value());
    }

    private void updateLines(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 250;
        lines.clear();
        cachedWidth = 100;
        if (client.level == null) {
            title = "";
            return;
        }
        Scoreboard scoreboard = client.level.getScoreboard();
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) {
            title = "";
            return;
        }
        title = objective.getDisplayName().getString();
        Collection<PlayerScoreEntry> scoreEntries = scoreboard.listPlayerScores(objective);
        Comparator<RankedScore> heapOrder = Comparator
                .comparingInt((RankedScore ranked) -> ranked.entry().value())
                .thenComparing(Comparator.comparingInt(RankedScore::index).reversed());
        PriorityQueue<RankedScore> topScores = new PriorityQueue<>(16, heapOrder);
        int index = 0;
        for (PlayerScoreEntry entry : scoreEntries) {
            if (entry.isHidden()) {
                index++;
                continue;
            }
            RankedScore candidate = new RankedScore(entry, index);
            if (topScores.size() < 15) {
                topScores.add(candidate);
            } else if (heapOrder.compare(candidate, topScores.peek()) > 0) {
                topScores.poll();
                topScores.add(candidate);
            }
            index++;
        }
        List<RankedScore> orderedScores = new ArrayList<>(topScores);
        orderedScores.sort(Comparator
                .comparingInt((RankedScore ranked) -> ranked.entry().value()).reversed()
                .thenComparingInt(RankedScore::index));
        for (RankedScore ranked : orderedScores) {
            PlayerScoreEntry entry = ranked.entry();
            String text = entry.ownerName().getString();
            if (!hideNumbers.value()) {
                text += "  " + entry.value();
            }
            lines.add(new ScoreLine(text));
            cachedWidth = Math.max(cachedWidth, client.font.width(text));
        }
    }

    private record RankedScore(PlayerScoreEntry entry, int index) {}

    private record ScoreLine(String text) {}
}
