package com.micaftic.morpher.client.gui.design;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.core.api.resource.ResourceApi;
import com.micaftic.morpher.core.gpu.BlurStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Drawing primitives shared by every Fox screen.
 *
 * <p>Everything is expressed in GUI logical pixels, which is the unit the design boards use
 * (960 x 540 boards are the same logical space as a 1920 x 1080 window at GUI scale 2).
 * Widget {@code hover}/{@code selected} state is passed in; hit testing stays with the screen.</p>
 */
public final class FoxDraw {
    private static final ResourceLocation ICONS =
            ResourceApi.nativeId(YesSteveModel.MOD_ID, "texture/ui_icons.png");
    /** Brand mark shown in the top-left corner of the shell (design board 01). */
    private static final ResourceLocation BRAND =
            ResourceApi.nativeId(YesSteveModel.MOD_ID, "texture/mod_icon.png");
    private static boolean iconsFiltered;

    /** Corner radius bands, in design pixels at the 960 x 540 canvas (multiply by shell scale). */
    public static final int RADIUS_SHELL = 10;
    public static final int RADIUS_PANEL = 7;
    public static final int RADIUS_CARD = 5;
    public static final int RADIUS_CONTROL = 4;

    private FoxDraw() {
    }

    /** Scales a design radius by the shell's proportional factor, never below 2px. */
    public static int radius(float scale, int base) {
        return Math.max(2, Math.round(base * Math.max(0.6f, scale)));
    }

    // ---------------------------------------------------------------- primitives

    public static void fill(GuiGraphics g, int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + h, argb);
    }

    public static void hline(GuiGraphics g, int x, int y, int w, int argb) {
        fill(g, x, y, w, 1, argb);
    }

    public static void vline(GuiGraphics g, int x, int y, int h, int argb) {
        fill(g, x, y, 1, h, argb);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        hline(g, x, y, w, argb);
        hline(g, x, y + h - 1, w, argb);
        vline(g, x, y, h, argb);
        vline(g, x + w - 1, y, h, argb);
    }

    /** Rect with rounded corners; the designs only use small radii, so a coarse mask is enough. */
    public static void roundFill(GuiGraphics g, int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (r == 0) {
            fill(g, x, y, w, h, argb);
            return;
        }
        fill(g, x + r, y, w - 2 * r, h, argb);
        fill(g, x, y + r, r, h - 2 * r, argb);
        fill(g, x + w - r, y + r, r, h - 2 * r, argb);
        for (int row = 0; row < r; row++) {
            double dy = r - 0.5 - row;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            fill(g, x + inset, y + row, r - inset, 1, argb);
            fill(g, x + w - r, y + row, r - inset, 1, argb);
            fill(g, x + inset, y + h - 1 - row, r - inset, 1, argb);
            fill(g, x + w - r, y + h - 1 - row, r - inset, 1, argb);
        }
    }

    /** Rounded rect whose bottom corners only are rounded (cards with a square top edge). */
    public static void roundFillBottom(GuiGraphics g, int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (r == 0) {
            fill(g, x, y, w, h, argb);
            return;
        }
        fill(g, x, y, w, h - r, argb);
        for (int row = 0; row < r; row++) {
            double dy = r - 0.5 - row;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            fill(g, x + inset, y + h - r + row, w - 2 * inset, 1, argb);
        }
    }

    /** 1px rounded border (arc pixels + straight edges), matched to {@link #roundFill}. */
    public static void roundOutline(GuiGraphics g, int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (r == 0) {
            outline(g, x, y, w, h, argb);
            return;
        }
        hline(g, x + r, y, w - 2 * r, argb);
        hline(g, x + r, y + h - 1, w - 2 * r, argb);
        vline(g, x, y + r, h - 2 * r, argb);
        vline(g, x + w - 1, y + r, h - 2 * r, argb);
        for (int row = 0; row < r; row++) {
            double dy = r - 0.5 - row;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            fill(g, x + inset, y + row, 1, 1, argb);
            fill(g, x + w - 1 - inset, y + row, 1, 1, argb);
            fill(g, x + inset, y + h - 1 - row, 1, 1, argb);
            fill(g, x + w - 1 - inset, y + h - 1 - row, 1, 1, argb);
        }
    }

    /** Rounded surface: fill plus hairline border, the default container in the Fox boards. */
    public static void surface(GuiGraphics g, int x, int y, int w, int h, int radius, int fill,
                               int border) {
        roundFill(g, x, y, w, h, radius, fill);
        if ((border >>> 24) != 0) {
            roundOutline(g, x, y, w, h, radius, border);
        }
    }

    /**
     * Paints the pixels outside a rounded corner with {@code mask}.
     *
     * <p>Used after a texture / 3D preview has been blitted into a rect: there is no stencil clip in
     * the GUI pipeline, so the four corner arcs are covered with the surface the card sits on and
     * the card reads as properly rounded.</p>
     */
    public static void roundCornerMask(GuiGraphics g, int x, int y, int w, int h, int radius, int mask) {
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (r == 0 || (mask >>> 24) == 0) {
            return;
        }
        for (int row = 0; row < r; row++) {
            double dy = r - 0.5 - row;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            if (inset <= 0) {
                continue;
            }
            fill(g, x, y + row, inset, 1, mask);
            fill(g, x + w - inset, y + row, inset, 1, mask);
            fill(g, x, y + h - 1 - row, inset, 1, mask);
            fill(g, x + w - inset, y + h - 1 - row, inset, 1, mask);
        }
    }

    public static void scrim(GuiGraphics g, int w, int h, int argb) {
        fill(g, 0, 0, w, h, argb);
    }

    /** Queues a blurred backdrop patch for the given rectangle (falls back to a flat tint). */
    public static void blur(GuiGraphics g, int x, int y, int w, int h, float radius, int tint) {
        if (w <= 0 || h <= 0) {
            return;
        }
        try {
            BlurStack.pushBlur(x, y, w, h, 0.0f, radius, tint);
            BlurStack.flush(g);
        } catch (Throwable ignored) {
            fill(g, x, y, w, h, tint);
        }
    }

    // ------------------------------------------------------------------- icons

    private static void ensureIconFilter() {
        if (iconsFiltered) {
            return;
        }
        try {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(ICONS);
            if (texture != null) {
                texture.setFilter(true, false);
            }
            iconsFiltered = true;
        } catch (Throwable ignored) {
            // Leave the texture at its default filter; the atlas still renders.
        }
    }

    /**
     * Brand mark (mod icon) inside a rounded tile — the top-left anchor of the shell.
     *
     * <p>The source image is a square illustration; it is stretched over the tile and the four
     * corner arcs are masked with the shell colour so the tile reads as a rounded rectangle
     * instead of a square badge.</p>
     */
    public static void brandTile(GuiGraphics g, int x, int y, int w, int h, int radius, boolean hover) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int r = Math.max(2, Math.min(radius, Math.min(w, h) / 2));
        roundFill(g, x, y, w, h, r, hover ? FoxPalette.SURFACE_4 : FoxPalette.SURFACE_3);
        try {
            g.flush();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            g.blit(BRAND, x, y, 0.0f, 0.0f, w, h, w, h);
            roundCornerMask(g, x, y, w, h, r, 0xF0171717);
        } catch (Throwable ignored) {
            icon(g, FoxIcon.BOX, x + 2, y + 2, Math.max(1, Math.min(w, h) - 4), FoxPalette.TEXT_SOFT);
        }
        roundOutline(g, x, y, w, h, r, hover ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
    }

    public static void icon(GuiGraphics g, FoxIcon icon, int x, int y, int size, int argb) {
        if (icon == null || size <= 0) {
            return;
        }
        ensureIconFilter();
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float gr = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(r, gr, b, a);
        g.blit(ICONS, x, y, size, size, icon.u, icon.v, FoxIcon.CELL, FoxIcon.CELL,
                FoxIcon.ATLAS_WIDTH, FoxIcon.ATLAS_HEIGHT);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    /** Icon centred inside the given box. */
    public static void iconCentered(GuiGraphics g, FoxIcon icon, int x, int y, int boxW, int boxH,
                                    int size, int argb) {
        icon(g, icon, x + (boxW - size) / 2, y + (boxH - size) / 2, size, argb);
    }

    // -------------------------------------------------------------------- text

    public static void text(GuiGraphics g, Font font, Component text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, false);
    }

    public static void text(GuiGraphics g, Font font, String text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, false);
    }

    public static void textShadow(GuiGraphics g, Font font, Component text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, true);
    }

    /** Draws text at a fractional scale (1.5x for titles, 2x for hero numbers). */
    public static void textScaled(GuiGraphics g, Font font, Component text, float x, float y,
                                  float scale, int argb) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, text, 0, 0, argb, false);
        g.pose().popPose();
    }

    public static void textScaled(GuiGraphics g, Font font, String text, float x, float y,
                                  float scale, int argb) {
        textScaled(g, font, Component.literal(text), x, y, scale, argb);
    }

    public static void textCentered(GuiGraphics g, Font font, Component text, int centerX, int y,
                                    int argb) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, argb, false);
    }

    public static void textRight(GuiGraphics g, Font font, Component text, int rightX, int y,
                                 int argb) {
        g.drawString(font, text, rightX - font.width(text), y, argb, false);
    }

    public static String ellipsize(Font font, String value, int maxWidth) {
        String text = value == null ? "" : value;
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "…";
        int keep = text.length();
        while (keep > 0 && font.width(text.substring(0, keep) + ellipsis) > maxWidth) {
            keep--;
        }
        return text.substring(0, Math.max(0, keep)) + ellipsis;
    }

    public static java.util.List<String> wrap(Font font, String value, int maxWidth, int maxLines) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (value == null || value.isBlank() || maxWidth <= 0) {
            return lines;
        }
        String remaining = value.replace('\n', ' ').trim();
        while (!remaining.isBlank() && lines.size() < maxLines) {
            int keep = remaining.length();
            while (keep > 0 && font.width(remaining.substring(0, keep)) > maxWidth) {
                keep--;
            }
            if (keep <= 0) {
                break;
            }
            int space = remaining.lastIndexOf(' ', keep);
            if (space > 0) {
                keep = space;
            }
            lines.add(remaining.substring(0, keep).trim());
            remaining = remaining.substring(keep).trim();
        }
        return lines;
    }

    // ------------------------------------------------------------------ widgets

    /** 22x22 icon button: translucent tile, accent hairline when it is the active toggle. */
    public static void iconButton(GuiGraphics g, FoxIcon icon, int x, int y, int size, boolean hover,
                                  boolean active) {
        int bg = active ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.HOVER : 0x00000000;
        if ((bg >>> 24) != 0) {
            roundFill(g, x, y, size, size, RADIUS_CONTROL, bg);
        }
        if (hover || active) {
            roundOutline(g, x, y, size, size, RADIUS_CONTROL, active ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        }
        int glyph = size >= 18 ? 14 : 12;
        iconCentered(g, icon, x, y, size, size, glyph,
                active ? FoxPalette.ACCENT : hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
    }

    /** Filled primary action (accent). */
    public static void primaryButton(GuiGraphics g, Font font, Component label, int x, int y, int w,
                                     int h, boolean hover) {
        int bg = hover ? FoxPalette.ACCENT_HOVER : FoxPalette.ACCENT;
        roundFill(g, x, y, w, h, RADIUS_CONTROL, bg);
        textCentered(g, font, label, x + w / 2, y + (h - 8) / 2, FoxPalette.ON_ACCENT);
    }

    /** Quiet button used for secondary actions in the same row as a primary action. */
    public static void ghostButton(GuiGraphics g, Font font, Component label, int x, int y, int w,
                                   int h, boolean hover) {
        if (hover) {
            roundFill(g, x, y, w, h, RADIUS_CONTROL, FoxPalette.HOVER);
        }
        roundOutline(g, x, y, w, h, RADIUS_CONTROL, hover ? FoxPalette.OUTLINE : 0x00000000);
        textCentered(g, font, label, x + w / 2, y + (h - 8) / 2,
                hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
    }

    /** Right-aligned value pill with a trailing chevron, used for every dropdown in the boards. */
    public static void dropdown(GuiGraphics g, Font font, Component value, int x, int y, int w, int h,
                                boolean hover, boolean open) {
        roundFill(g, x, y, w, h, RADIUS_CONTROL, hover || open ? FoxPalette.HOVER : FoxPalette.SURFACE_3);
        roundOutline(g, x, y, w, h, RADIUS_CONTROL, open ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        int chevron = 8;
        text(g, font, Component.literal(ellipsize(font, value.getString(), w - 24)), x + 8,
                y + (h - 8) / 2, FoxPalette.TEXT);
        icon(g, FoxIcon.CHEVRON_DOWN, x + w - chevron - 7, y + (h - 5) / 2, 5,
                FoxPalette.TEXT_SOFT);
    }

    /** Switch track used for every boolean row. */
    public static void toggle(GuiGraphics g, int x, int y, boolean on, boolean hover) {
        int w = 24;
        int h = 12;
        roundFill(g, x, y, w, h, 6, on ? (hover ? FoxPalette.ACCENT_HOVER : FoxPalette.ACCENT)
                : (hover ? FoxPalette.SURFACE_5 : FoxPalette.SURFACE_4));
        int knob = 8;
        int knobX = on ? x + w - knob - 2 : x + 2;
        roundFill(g, knobX, y + 2, knob, knob, 4, on ? 0xFFFFFFFF : FoxPalette.TEXT_SOFT);
    }

    /** Horizontal slider with a filled left segment. */
    public static void slider(GuiGraphics g, int x, int y, int w, float value, boolean hover) {
        int track = 3;
        int trackY = y + 4;
        roundFill(g, x, trackY, w, track, 1, FoxPalette.SURFACE_4);
        int filled = Math.round(w * Math.max(0.0f, Math.min(1.0f, value)));
        if (filled > 0) {
            roundFill(g, x, trackY, filled, track, 1, FoxPalette.ACCENT);
        }
        int knobX = Math.max(x, Math.min(x + w - 5, x + filled - 2));
        roundFill(g, knobX, y + 1, 5, 9, 2, hover ? FoxPalette.ACCENT_HOVER : FoxPalette.TEXT);
    }

    /** Segmented pair, e.g. GPU / compatibility mode. */
    public static void segmented(GuiGraphics g, Font font, Component left, Component right, int x,
                                 int y, int w, int h, boolean leftSelected, boolean hoverLeft,
                                 boolean hoverRight) {
        int half = w / 2;
        roundFill(g, x, y, w, h, RADIUS_CONTROL, FoxPalette.SURFACE_3);
        roundOutline(g, x, y, w, h, RADIUS_CONTROL, FoxPalette.OUTLINE);
        if (leftSelected) {
            roundFill(g, x, y, half, h, RADIUS_CONTROL, FoxPalette.ACCENT);
        } else if (hoverLeft) {
            roundFill(g, x, y, half, h, RADIUS_CONTROL, FoxPalette.HOVER);
        }
        if (!leftSelected) {
            roundFill(g, x + half, y, w - half, h, RADIUS_CONTROL, hoverRight ? FoxPalette.HOVER
                    : FoxPalette.SURFACE_4);
        }
        textCentered(g, font, left, x + half / 2, y + (h - 8) / 2,
                leftSelected ? FoxPalette.ON_ACCENT : FoxPalette.TEXT_SOFT);
        textCentered(g, font, right, x + half + (w - half) / 2, y + (h - 8) / 2,
                leftSelected ? FoxPalette.TEXT_SOFT : FoxPalette.TEXT);
    }

    /** Thin scrollbar; {@code thumb} is a 0..1 position, {@code ratio} the visible fraction. */
    public static void scrollbar(GuiGraphics g, int x, int y, int h, float thumb, float ratio,
                                 boolean hover) {
        if (h <= 0) {
            return;
        }
        roundFill(g, x, y, 3, h, 1, FoxPalette.SURFACE_2);
        int thumbH = Math.max(18, Math.round(h * Math.max(0.08f, ratio)));
        int span = Math.max(0, h - thumbH);
        int thumbY = y + Math.round(span * Math.max(0.0f, Math.min(1.0f, thumb)));
        roundFill(g, x, thumbY, 3, thumbH, 1, hover ? FoxPalette.ACCENT : FoxPalette.SURFACE_5);
    }

    /** Selection check used on model cards (board 01/04). */
    public static void checkDot(GuiGraphics g, int x, int y, boolean checked, boolean multi) {
        if (multi) {
            roundFill(g, x, y, 12, 12, 3, checked ? FoxPalette.ACCENT : 0x66000000);
            roundOutline(g, x, y, 12, 12, 3, checked ? FoxPalette.ACCENT : FoxPalette.OUTLINE);
            if (checked) {
                icon(g, FoxIcon.CHECK, x + 2, y + 2, 8, FoxPalette.ON_ACCENT);
            }
        } else {
            icon(g, FoxIcon.CIRCLE_CHECK, x, y, 12, FoxPalette.ACCENT);
        }
    }

    /**
     * Model name printed straight onto a card's own artwork (no band, no plate).
     *
     * <p>Models that ship {@code gui_background}/{@code gui_foreground} already draw their own
     * name area, and cutting a separate band out of the card makes the art stop short of the card
     * edge (the "背景没和卡片对齐" report). Here the label is just shadowed text over the bottom of
     * the art, so the artwork keeps covering the whole card.</p>
     */
    public static void overlayLabel(GuiGraphics g, Font font, Component label, int x, int y,
                                    int w, int h, boolean selected) {
        int bandH = Math.max(12, Math.min(20, h / 8));
        int textY = y + h - bandH + (bandH - 8) / 2;
        textShadow(g, font, Component.literal(ellipsize(font, label.getString(), w - 8)), x + 4, textY,
                selected ? FoxPalette.ACCENT : FoxPalette.TEXT);
    }

    /** Small caption band with the model name (bottom of every card, bottom corners rounded). */
    public static void captionBand(GuiGraphics g, Font font, Component label, int x, int y, int w,
                                   int h, boolean selected) {
        captionBand(g, font, label, x, y, w, h, selected, false);
    }

    /**
     * Caption band variant.
     *
     * @param translucent keep the card art visible underneath — used for models that ship their own
     *                    {@code gui_background}/{@code gui_foreground} card design (their name plate
     *                    is part of the art, so an opaque band would cover it)
     */
    public static void captionBand(GuiGraphics g, Font font, Component label, int x, int y, int w,
                                   int h, boolean selected, boolean translucent) {
        roundFillBottom(g, x, y, w, h, RADIUS_CARD, translucent ? 0x59000000 : 0xA8000000);
        if (selected) {
            fill(g, x, y, w, 1, FoxPalette.ACCENT);
        }
        textShadow(g, font, Component.literal(ellipsize(font, label.getString(), w - 8)), x + 4,
                y + (h - 8) / 2, FoxPalette.TEXT);
    }
}
