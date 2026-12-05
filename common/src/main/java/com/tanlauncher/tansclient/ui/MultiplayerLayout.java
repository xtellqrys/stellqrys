package com.tanlauncher.tansclient.ui;

public final class MultiplayerLayout {
    private static final int SIDE_MARGIN = 16;
    private static final int FOOTER_MARGIN = 8;
    private static final int LIST_GAP = 4;
    private static final int SEARCH_GAP = 4;

    private MultiplayerLayout() {}

    public static Layout calculate(int width, int height, int actionCount) {
        int safeWidth = Math.max(1, width);
        int safeHeight = Math.max(1, height);
        int searchTop = Math.min(24, Math.max(8, safeHeight / 6));
        int searchHeight = Math.min(18, Math.max(12, safeHeight / 10));
        int listTop = searchTop + searchHeight * 2 + SEARCH_GAP * 2;

        int actionWidth = Math.max(1, Math.min(660, safeWidth - SIDE_MARGIN * 2));
        int desiredColumns = actionWidth >= 420 ? 3 : actionWidth >= 128 ? 2 : 1;
        int columns = Math.min(Math.max(0, actionCount), desiredColumns);
        int rows = columns == 0 ? 0 : (actionCount + columns - 1) / columns;
        int buttonGap = safeHeight >= 240 ? 4 : 2;
        int availableButtonHeight = rows == 0
                ? 0
                : (safeHeight - FOOTER_MARGIN - listTop - LIST_GAP
                        - buttonGap * (rows - 1)) / rows;
        int buttonHeight = rows == 0 ? 0 : Math.max(1, Math.min(18, availableButtonHeight));
        int footerTop = safeHeight - FOOTER_MARGIN - rows * buttonHeight
                - Math.max(0, rows - 1) * buttonGap;
        int listHeight = Math.max(0, footerTop - listTop - LIST_GAP);
        int columnGap = 6;
        int buttonWidth = columns == 0
                ? 0
                : Math.max(1, (actionWidth - columnGap * (columns - 1)) / columns);

        return new Layout(
                searchTop,
                searchHeight,
                listTop,
                listHeight,
                actionWidth,
                columns,
                rows,
                buttonWidth,
                buttonHeight,
                buttonGap,
                columnGap,
                footerTop
        );
    }

    public record Layout(
            int searchTop,
            int searchHeight,
            int listTop,
            int listHeight,
            int actionWidth,
            int columns,
            int rows,
            int buttonWidth,
            int buttonHeight,
            int buttonGap,
            int columnGap,
            int footerTop
    ) {}
}
