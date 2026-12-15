package com.micaftic.morpher.core.gui;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.core.gpu.BlurStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class RoulettePanelStyle {
    /** 新版图标集（与界面同一个 ui_icons.png，48px 单元格，8 列）。 */
    private static final ResourceLocation UI_ICONS = com.micaftic.morpher.core.api.resource.ResourceApi.nativeId(YesSteveModel.MOD_ID, "texture/ui_icons.png");
    private static final int ICON_CELL = 48;
    private static final int ICON_COLUMNS = 8;
    private static final int ICON_ATLAS_H = 432;

    public static final int BG = 0x90171A1D;
    public static final int PANEL = 0x4A34424A;
    public static final int PANEL_HOVER = 0x66576B76;
    public static final int PANEL_ACTIVE = 0x625E7784;
    public static final int GLASS = 0x60405058;
    public static final int BORDER = 0x6EE4F5FF;
    public static final int RED = 0xFFE05252;
    public static final int RED_SOFT = 0x77E05252;
    public static final int TEXT = 0xFFEDE1CC;
    public static final int MUTED = 0xFF9A9A9A;
    public static final int ICON = 18;

    private RoulettePanelStyle() {
    }

    /** 图标槽位，映射到 {@code ui_icons.png}（48px 单元格，8 列）；MINUS 无字形，画短横线。 */
    public enum Glyph {
        MODEL(0, 0),
        SETTINGS(3, 0),
        ROULETTE(4, 3),
        APPLY(4, 1),
        RELOAD(3, 2),
        UP(1, 1),
        ROOT(5, 2),
        CLEAR(6, 1),
        CANCEL(3, 1),
        CLOSE(3, 1),
        SAVE(5, 4),
        DELETE(7, 4),
        CREATE(0, 5),
        MOVE(3, 6),
        PLUS(0, 5),
        MINUS(-1, -1),
        INFO(1, 2),
        CHECK(4, 1);

        public final int column;
        public final int row;

        Glyph(int column, int row) {
            this.column = column;
            this.row = row;
        }
    }

    public static void fill(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + h, color);
    }

    public static void border(GuiGraphics g, int x, int y, int w, int h, int color) {
        fill(g, x, y, w, 1, color);
        fill(g, x, y + h - 1, w, 1, color);
        fill(g, x, y, 1, h, color);
        fill(g, x + w - 1, y, 1, h, color);
    }

    public static void glassPanel(GuiGraphics g, int x, int y, int w, int h) {
        blurGlass(g, x, y, w, h, 0x34F1FBFF, 8.0f);
        fill(g, x, y, w, h, GLASS);
        border(g, x, y, w, h, BORDER);
    }

    public static void secondaryGlassPanel(GuiGraphics g, int x, int y, int w, int h) {
        blurGlass(g, x, y, w, h, 0x58F7FBFF, 12.0f);
        fill(g, x, y, w, h, 0xD21F282E);
        border(g, x, y, w, h, 0xC8E4F5FF);
    }

    public static void blurGlass(GuiGraphics g, int x, int y, int w, int h, int tint, float radius) {
        if (w <= 0 || h <= 0) {
            return;
        }
        BlurStack.pushBlur(x, y, w, h, 0.0f, radius, tint);
        BlurStack.flush(g);
    }

    public static void iconButton(GuiGraphics g, int mouseX, int mouseY, int x, int y, Glyph glyph, boolean active) {
        boolean hover = active && inside(mouseX, mouseY, x, y, ICON, ICON);
        fill(g, x, y, ICON, ICON, !active ? 0x44282828 : hover ? PANEL_HOVER : 0x66303030);
        border(g, x, y, ICON, ICON, !active ? 0x22888888 : hover ? RED : 0x33FFFFFF);
        drawIcon(g, glyph, x + 1, y + 1);
    }

    public static void drawIcon(GuiGraphics g, Glyph glyph, int x, int y) {
        if (glyph.column < 0) {
            fill(g, x + 4, y + 7, 8, 2, 0xFFFFFFFF);
            return;
        }
        g.blit(UI_ICONS, x, y, 16, 16,
                glyph.column * ICON_CELL, glyph.row * ICON_CELL,
                ICON_CELL, ICON_CELL, ICON_COLUMNS * ICON_CELL, ICON_ATLAS_H);
    }

    public static void drawCentered(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    public static String trim(Font font, String value, int maxWidth) {
        String text = value == null ? "" : value;
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int keep = text.length();
        while (keep > 0 && font.width(text.substring(0, keep) + ellipsis) > maxWidth) {
            keep--;
        }
        return text.substring(0, Math.max(0, keep)) + ellipsis;
    }

    public static boolean inside(double px, double py, int x, int y, int w, int h) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }
}
