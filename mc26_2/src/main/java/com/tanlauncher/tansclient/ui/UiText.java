package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class UiText {
    private static final String[] ASCII_STRINGS = createAsciiStrings();

    private UiText() {}

    public static void drawTracked(GuiGraphicsExtractor graphics, Font font, String text, int x, int y,
                                   int color, int tracking) {
        int cursor = x;
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            String character = value < ASCII_STRINGS.length
                    ? ASCII_STRINGS[value]
                    : Character.toString(value);
            Component glyph = UiTheme.text(character);
            graphics.text(font, glyph, cursor, y, color, false);
            cursor += font.width(glyph) + tracking;
        }
    }

    public static void drawTrackedCentered(GuiGraphicsExtractor graphics, Font font, String text, int centerX, int y,
                                           int color, int tracking) {
        graphics.text(font, UiTheme.text(text),
                centerX - trackedWidth(font, text, tracking) / 2, y, color, false);
    }

    public static int trackedWidth(Font font, String text, int tracking) {
        return text.isEmpty() ? 0 : font.width(UiTheme.text(text)) + tracking * (text.length() - 1);
    }

    public static String clamp(Font font, String text, int maxWidth) {
        if (font.width(UiTheme.text(text)) <= maxWidth) {
            return text;
        }
        String shortened = text;
        while (!shortened.isEmpty() && font.width(UiTheme.text(shortened + "...")) > maxWidth) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    public static int centeredY(Font font, int top, int height) {
        return top + (height - font.lineHeight) / 2;
    }

    public static void drawShadow(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
        graphics.text(font, UiTheme.text(text), x, y, color, true);
    }

    public static List<String> wrap(Font font, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (maxWidth <= 0 || maxLines <= 0 || text.isBlank()) {
            return lines;
        }
        ArrayDeque<String> words = new ArrayDeque<>();
        for (String word : text.trim().split("\\s+")) {
            words.addLast(word);
        }
        StringBuilder line = new StringBuilder();
        boolean truncated = false;
        while (!words.isEmpty()) {
            String word = words.removeFirst();
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.width(UiTheme.text(candidate)) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (!line.isEmpty()) {
                if (lines.size() == maxLines - 1) {
                    truncated = true;
                    break;
                }
                lines.add(line.toString());
                line.setLength(0);
                words.addFirst(word);
                continue;
            }
            String fitting = clamp(font, word, maxWidth);
            if (!word.equals(fitting)) {
                line.append(fitting);
                truncated = true;
                break;
            }
            line.append(word);
            if (lines.size() == maxLines - 1) {
                truncated = !words.isEmpty();
                break;
            }
            lines.add(line.toString());
            line.setLength(0);
        }
        if (!line.isEmpty()) {
            if (lines.size() < maxLines) {
                lines.add(line.toString());
            } else {
                truncated = true;
            }

        }
        if (truncated && !lines.isEmpty()) {
            String last = lines.get(lines.size() - 1);
            while (!last.isEmpty() && font.width(UiTheme.text(last + "...")) > maxWidth) {
                last = last.substring(0, last.length() - 1);
            }
            lines.set(lines.size() - 1, last + "...");
        }
        return lines;
    }

    private static String[] createAsciiStrings() {
        String[] strings = new String[128];
        for (int index = 0; index < strings.length; index++) {
            strings[index] = Character.toString((char) index);
        }
        return strings;
    }
}
