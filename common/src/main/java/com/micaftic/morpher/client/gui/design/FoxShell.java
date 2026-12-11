package com.micaftic.morpher.client.gui.design;

/**
 * Resolved geometry for one Fox screen.
 *
 * <p>Every fixed measurement is multiplied by a {@link #scale} factor derived from the window's
 * logical size relative to the 960 x 540 design canvas, so the interface keeps its proportions on
 * any resolution and any Minecraft GUI scale. The factor is clamped: below 0.75 the furniture
 * would stop being legible, above 1.35 the panels would waste space on large monitors. The
 * remaining space is given to content (card columns, list rows), which is how the boards behave at
 * GUI scale 3 and 4.</p>
 */
public final class FoxShell {
    public final int screenWidth;
    public final int screenHeight;
    /** Proportional factor applied to every fixed measurement. */
    public final float scale;

    public final int inset;
    public final int frameX;
    public final int frameY;
    public final int frameW;
    public final int frameH;

    public final int railX;
    public final int railW;
    public final int contentX;
    public final int contentW;

    public final int titleX;
    public final int titleY;
    public final int metaY;
    /** Title text scale (1.5 at the design size). */
    public final float titleTextScale;

    public final int toolbarX;
    public final int toolbarY;
    public final int toolbarH;
    /** How many rows the toolbar needs at this width (1 or 2). */
    public final int toolbarRows;

    public final int bodyTop;
    public final int bodyBottom;

    public final int footerY;
    public final int rightEdge;

    public final boolean compact;
    public final boolean showDetail;
    /** Sub-navigation is drawn as a horizontal chip row instead of a column. */
    public final boolean compactSubNav;

    private FoxShell(int screenWidth, int screenHeight) {
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.scale = clampf(Math.min(screenWidth / 960.0f, screenHeight / 540.0f), 0.75f, 1.35f);
        this.compact = screenWidth < 620 * scale || screenHeight < 340 * scale;

        this.inset = Math.max(4, Math.round(8 * scale));
        this.frameX = inset;
        this.frameY = inset;
        this.frameW = Math.max(1, screenWidth - inset * 2);
        this.frameH = Math.max(1, screenHeight - inset * 2);

        this.railW = Math.max(24, Math.round(40 * scale));
        this.railX = frameX;
        this.contentX = frameX + railW + Math.max(2, Math.round(4 * scale));
        this.rightEdge = frameX + frameW - Math.max(2, Math.round(4 * scale));
        this.contentW = Math.max(1, rightEdge - contentX);

        this.titleX = contentX;
        this.titleY = frameY + Math.round(8 * scale);
        this.metaY = frameY + Math.round(15 * scale);
        this.titleTextScale = Math.max(1.0f, Math.min(1.6f, 1.5f * scale));

        this.toolbarX = contentX;
        this.toolbarH = Math.max(16, Math.round(22 * scale));
        this.toolbarY = frameY + Math.round((compact ? 30 : 32) * scale);
        this.toolbarRows = computeToolbarRows();
        int rowsGap = Math.max(2, Math.round(3 * scale));
        this.bodyTop = toolbarY + toolbarRows * toolbarH + (toolbarRows - 1) * rowsGap
                + Math.max(6, Math.round(12 * scale));

        this.footerY = frameY + frameH - Math.max(16, Math.round(22 * scale));
        this.bodyBottom = footerY - Math.max(6, Math.round(8 * scale));

        this.showDetail = contentW >= 520 * scale && (bodyBottom - bodyTop) >= 170 * scale;
        this.compactSubNav = contentW < 470 * scale;
    }

    public static FoxShell of(int width, int height) {
        return new FoxShell(width, height);
    }

    /**
     * The model toolbar holds a search field plus ten icon buttons; when they do not fit on one
     * row the shell reserves a second row instead of dropping controls, so every action stays
     * reachable at high GUI scales.
     */
    private int computeToolbarRows() {
        int searchW = Math.min(Math.round(260 * scale),
                Math.max(Math.round(120 * scale), contentW / 3));
        int buttons = 10;
        int slot = Math.max(16, Math.round(22 * scale)) + Math.max(2, Math.round(4 * scale));
        int needed = searchW + Math.round(8 * scale) + buttons * slot + 3 * Math.round(6 * scale);
        return needed <= contentW ? 1 : 2;
    }

    public int bodyHeight() {
        return Math.max(0, bodyBottom - bodyTop);
    }

    public int toolbarRowH() {
        return toolbarH;
    }

    /**
     * Detail pane width: 24% of the content width, clamped to the board's proportional band so the
     * preview never collapses and never swallows the grid.
     */
    public int detailWidth() {
        if (!showDetail) {
            return 0;
        }
        int min = Math.round(168 * scale);
        int max = Math.round(220 * scale);
        return Math.max(min, Math.min(max, Math.round(contentW * 0.24f)));
    }

    public int gridWidth() {
        int detail = detailWidth();
        return detail == 0 ? contentW : contentW - detail - Math.max(6, Math.round(12 * scale));
    }

    /** Icon rail slot for a tab index (0..n-1). */
    public int[] navSlot(int index) {
        int slotH = Math.max(18, Math.round(24 * scale));
        int gap = Math.max(2, Math.round(6 * scale));
        int top = frameY + Math.round((compact ? 36 : 43) * scale) + index * (slotH + gap);
        return new int[]{railX + 2, top, Math.max(1, railW - 4), slotH};
    }

    /** Bottom rail slot (leave game). */
    public int[] navBottomSlot() {
        int slotH = Math.max(16, Math.round(23 * scale));
        return new int[]{railX + 2, frameY + frameH - slotH - 4, Math.max(1, railW - 4), slotH};
    }

    /**
     * Brand mark slot at the top of the rail (design board 01 puts the mod icon above the tabs).
     * Square, centred in the rail, with the same 2px breathing room the tab slots use.
     */
    public int[] brandSlot() {
        int size = Math.max(16, Math.round(26 * scale));
        int x = railX + Math.max(1, (railW - size) / 2);
        int y = frameY + Math.max(4, Math.round(6 * scale));
        return new int[]{x, y, size, size};
    }

    /** Settings sub-navigation row rect (column layout). */
    public int[] subNavSlot(int index) {
        int top = frameY + Math.round((compact ? 34 : 38) * scale)
                + index * Math.max(20, Math.round(29 * scale));
        int w = Math.max(84, Math.round((compact ? 108 : 124) * scale));
        return new int[]{contentX + Math.round(8 * scale), top, w,
                Math.max(16, Math.round(22 * scale))};
    }

    /** Settings chip rect (horizontal layout used when the window is narrow). */
    public int[] subNavChip(int index, int count) {
        int gap = 4;
        int total = Math.max(1, contentW - Math.round(16 * scale));
        int cellW = Math.max(40, (total - gap * (count - 1)) / Math.max(1, count));
        int top = toolbarY;
        return new int[]{contentX + Math.round(8 * scale) + index * (cellW + gap), top, cellW,
                Math.max(16, Math.round(20 * scale))};
    }

    public int subNavHeight() {
        return Math.max(16, Math.round(22 * scale));
    }

    /** Left column of the settings content (title + rows), to the right of the sub-navigation. */
    public int settingsContentX() {
        if (compactSubNav) {
            return contentX;
        }
        int navW = Math.max(84, Math.round((compact ? 108 : 124) * scale));
        return contentX + navW + Math.max(8, Math.round(18 * scale));
    }

    public int settingsContentW() {
        return Math.max(80, rightEdge - settingsContentX());
    }

    /** Top of the settings body: below the sub-navigation column or the chip row. */
    public int settingsBodyTop() {
        if (compactSubNav) {
            return bodyTop + subNavHeight() + Math.max(6, Math.round(10 * scale));
        }
        return bodyTop - Math.round(4 * scale);
    }

    /** Standard control column on the right edge of a settings/panel row. */
    public int controlW() {
        int preferred = Math.round((compact ? 96 : 150) * scale);
        return Math.max(64, Math.min(preferred, Math.round(settingsContentW() * 0.42f)));
    }

    public int controlX() {
        return rightEdge - controlW();
    }

    public int rowHeight() {
        return Math.max(26, Math.round(34 * scale));
    }

    public int iconSize() {
        return Math.max(10, Math.round(14 * scale));
    }

    private static float clampf(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
