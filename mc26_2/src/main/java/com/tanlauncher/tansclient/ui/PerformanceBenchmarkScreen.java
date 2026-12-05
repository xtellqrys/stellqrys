package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.util.FrameBenchmark;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public final class PerformanceBenchmarkScreen extends MenuScaledScreen {
    private final Screen parent;
    private int panelLeft;
    private int panelWidth;
    private String status = "";

    public PerformanceBenchmarkScreen(Screen parent) {
        super(Component.literal("HTR FPS benchmark"));
        this.parent = parent;
    }

    @Override
    protected void initMenu() {
        panelWidth = Math.min(760, this.width - 40);
        panelLeft = (this.width - panelWidth) / 2;
        int buttonY = this.height - 34;
        int buttonGap = 8;
        int startWidth = 148;
        int cancelWidth = 66;
        int clearWidth = 96;
        int backWidth = 62;
        int controlsWidth = startWidth + cancelWidth + clearWidth + backWidth + buttonGap * 3;
        int controlsLeft = panelLeft + (panelWidth - controlsWidth) / 2;
        Button startButton = Button.builder(Component.literal("Start 30-second test"), button -> {
                    if (TansClient.startPerformanceBenchmark()) {
                        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), null);
                    } else {
                        status = "Join a Minecraft world before starting the test.";
                    }
                })
                .bounds(controlsLeft, buttonY, startWidth, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        startButton.active = Minecraft.getInstance().player != null
                && WaypointStore.currentContext(Minecraft.getInstance()).isPresent()
                && !TansClient.performanceBenchmark().isArmed();
        addRenderableWidget(startButton);
        Button cancelButton = Button.builder(Component.literal("Cancel"), button -> {
                    TansClient.performanceBenchmark().cancel();
                    status = "Benchmark cancelled.";
                })
                .bounds(controlsLeft + startWidth + buttonGap, buttonY,
                        cancelWidth, UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        cancelButton.active = TansClient.performanceBenchmark().isArmed();
        addRenderableWidget(cancelButton);
        addRenderableWidget(Button.builder(Component.literal("Clear results"), button -> {
                    try {
                        TansClient.clearPerformanceHistory();
                        status = "Benchmark results cleared.";
                    } catch (IOException error) {
                        status = "Could not clear results: " + error.getMessage();
                    }
                })
                .bounds(controlsLeft + startWidth + cancelWidth + buttonGap * 2, buttonY,
                        clearWidth, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                .bounds(controlsLeft + startWidth + cancelWidth + clearWidth + buttonGap * 3,
                        buttonY, backWidth, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        prepareMenuBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "HTR FPS BENCHMARK", "COMPARE GAMEPLAY PERFORMANCE");
        graphics.text(this.font, UiTheme.text(UiText.clamp(this.font,
                        "Measures rendered world frames for 30 seconds; menus and loading pauses are excluded.",
                        panelWidth)),
                panelLeft, 82, UiTheme.TEXT_SECONDARY);
        graphics.text(this.font, UiTheme.text(UiText.clamp(this.font,
                        "Use the same world, location, render distance, and graphics settings.",
                        panelWidth)),
                panelLeft, 96, UiTheme.TEXT_MUTED);

        FrameBenchmark benchmark = TansClient.performanceBenchmark();
        if (benchmark.isArmed()) {
            String state = benchmark.isRunning()
                    ? String.format(Locale.ROOT, "Test in progress: %.0f%%. Close this menu to resume sampling.",
                            benchmark.progress() * 100)
                    : "Test ready; return to the same world. Sampling starts on its next rendered frame.";
            graphics.text(this.font, UiTheme.text(UiText.clamp(this.font, state, panelWidth)),
                    panelLeft, 116, UiTheme.ACCENT);
        } else {
            graphics.text(this.font, UiTheme.text(UiText.clamp(this.font,
                            "Start the test to return to the world. Sampling begins during gameplay.",
                            panelWidth)),
                    panelLeft, 116, UiTheme.TEXT_SECONDARY);
        }

        List<FrameBenchmark.Snapshot> results = TansClient.performanceHistory();
        graphics.text(this.font, "Recent results", panelLeft, 144, UiTheme.TEXT);
        if (results.isEmpty()) {
            graphics.text(this.font, "No benchmark results yet.", panelLeft, 162, UiTheme.TEXT_MUTED);
        } else {
            int rowY = 162;
            for (int index = 0; index < Math.min(2, results.size()); index++) {
                FrameBenchmark.Snapshot result = results.get(index);
                graphics.text(this.font, UiTheme.text(UiText.clamp(this.font,
                                (index == 0 ? "Latest" : "Previous") + " · " + result.context(),
                                panelWidth)),
                        panelLeft, rowY, UiTheme.TEXT_SECONDARY);
                graphics.text(this.font, UiTheme.text(UiText.clamp(this.font, String.format(Locale.ROOT,
                                "Avg %.1f FPS | 1%% low %.1f FPS | %.1f sec | %,d frames",
                                result.averageFps(), result.onePercentLowFps(),
                                result.measuredMillis() / 1000.0, result.frameCount()),
                                panelWidth - 10)),
                        panelLeft + 10, rowY + 12, UiTheme.TEXT_MUTED);
                rowY += 36;
            }
        }
        if (!status.isBlank()) {
            graphics.text(this.font, UiTheme.text(UiText.clamp(this.font, status, panelWidth)),
                    panelLeft, this.height - 54,
                    status.startsWith("Could not") ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY);
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }
}
