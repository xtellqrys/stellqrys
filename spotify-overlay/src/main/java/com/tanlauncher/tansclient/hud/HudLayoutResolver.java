package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.core.Module;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class HudLayoutResolver {
    private static final int GAP = 4;
    private static final int GRID_STEP = 8;

    private HudLayoutResolver() {}

    public static boolean resolveOverlaps(List<? extends Module> modules, Minecraft client, float globalScale) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        if (screenWidth <= 0 || screenHeight <= 0) {
            return false;
        }

        List<Rectangle> placed = new ArrayList<>();
        boolean changed = false;
        for (Module candidate : modules) {
            if (!(candidate instanceof HudModule module) || !module.isEnabled()) {
                continue;
            }

            changed |= fitModule(module, client, globalScale, screenWidth, screenHeight);
            int width = module.renderedWidth(client, globalScale);
            int height = module.renderedHeight(client, globalScale);
            int x = module.screenX(client, globalScale);
            int y = module.screenY(client, globalScale);
            if (!fits(x, y, width, height, screenWidth, screenHeight)
                    || overlapsAny(x, y, width, height, placed)) {
                int[] position = findPosition(
                        x, y, width, height, screenWidth, screenHeight, placed);
                if (position != null) {
                    module.moveToScreen(position[0], position[1], client, globalScale);
                    x = module.screenX(client, globalScale);
                    y = module.screenY(client, globalScale);
                    changed = true;
                }
            }
            placed.add(new Rectangle(x, y, width, height));
        }
        return changed;
    }

    private static boolean fitModule(
            HudModule module,
            Minecraft client,
            float globalScale,
            int screenWidth,
            int screenHeight
    ) {
        int width = module.renderedWidth(client, globalScale);
        int height = module.renderedHeight(client, globalScale);
        if (width <= screenWidth && height <= screenHeight) {
            return false;
        }

        float baseWidth = width / module.scale();
        float baseHeight = height / module.scale();
        float fittingScale = Math.min(screenWidth / baseWidth, screenHeight / baseHeight);
        if (fittingScale >= 0.5F && fittingScale < module.scale()) {
            module.setScale(fittingScale);
            return true;
        }
        return false;
    }

    private static int[] findPosition(
            int preferredX,
            int preferredY,
            int width,
            int height,
            int screenWidth,
            int screenHeight,
            List<Rectangle> placed
    ) {
        int maxX = screenWidth - width;
        int maxY = screenHeight - height;
        if (maxX < 0 || maxY < 0) {
            return null;
        }

        Set<Integer> xCandidates = new LinkedHashSet<>();
        Set<Integer> yCandidates = new LinkedHashSet<>();
        addCandidate(xCandidates, preferredX, maxX);
        addCandidate(xCandidates, 0, maxX);
        addCandidate(xCandidates, maxX, maxX);
        addCandidate(yCandidates, preferredY, maxY);
        addCandidate(yCandidates, 0, maxY);
        addCandidate(yCandidates, maxY, maxY);
        for (Rectangle rectangle : placed) {
            addCandidate(xCandidates, rectangle.x - width - GAP, maxX);
            addCandidate(xCandidates, rectangle.x + rectangle.width + GAP, maxX);
            addCandidate(xCandidates, rectangle.x, maxX);
            addCandidate(xCandidates, rectangle.x + rectangle.width - width, maxX);
            addCandidate(yCandidates, rectangle.y - height - GAP, maxY);
            addCandidate(yCandidates, rectangle.y + rectangle.height + GAP, maxY);
            addCandidate(yCandidates, rectangle.y, maxY);
            addCandidate(yCandidates, rectangle.y + rectangle.height - height, maxY);
        }

        List<Integer> sortedX = xCandidates.stream()
                .sorted(Comparator.comparingInt(value -> Math.abs(value - preferredX)))
                .toList();
        List<Integer> sortedY = yCandidates.stream()
                .sorted(Comparator.comparingInt(value -> Math.abs(value - preferredY)))
                .toList();
        for (int y : sortedY) {
            for (int x : sortedX) {
                if (!overlapsAny(x, y, width, height, placed)) {
                    return new int[] {x, y};
                }
            }
        }

        for (int y = 0; y <= maxY; y += GRID_STEP) {
            for (int x = 0; x <= maxX; x += GRID_STEP) {
                if (!overlapsAny(x, y, width, height, placed)) {
                    return new int[] {x, y};
                }
            }
        }
        return null;
    }

    private static void addCandidate(Set<Integer> candidates, int position, int maximum) {
        if (position >= 0 && position <= maximum) {
            candidates.add(position);
        }
    }

    private static boolean overlapsAny(
            int x,
            int y,
            int width,
            int height,
            List<Rectangle> placed
    ) {
        for (Rectangle rectangle : placed) {
            if (x < rectangle.x + rectangle.width + GAP
                    && x + width + GAP > rectangle.x
                    && y < rectangle.y + rectangle.height + GAP
                    && y + height + GAP > rectangle.y) {
                return true;
            }
        }
        return false;
    }

    private static boolean fits(
            int x,
            int y,
            int width,
            int height,
            int screenWidth,
            int screenHeight
    ) {
        return x >= 0 && y >= 0 && x + width <= screenWidth && y + height <= screenHeight;
    }

    private record Rectangle(int x, int y, int width, int height) {}
}
