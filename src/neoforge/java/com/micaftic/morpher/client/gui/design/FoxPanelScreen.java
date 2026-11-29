package com.micaftic.morpher.client.gui.design;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Floating editor plate used by boards 07 and 19-23: a 24px inset panel with a title, an optional
 * subtitle, an icon toolbar, a body area and a footer note plus primary action.
 *
 * <p>Every editor in the mod (model settings, roulette, roulette layout, roulette settings, HUD
 * layout, action target picker) renders through this class so the six editors cannot drift
 * apart.</p>
 */
public abstract class FoxPanelScreen extends FoxBaseScreen {
    protected static final int GAP = 10;

    protected int panelX;
    protected int panelY;
    protected int panelW;
    protected int panelH;
    protected boolean compact;

    protected Component title = Component.empty();
    protected Component subtitle = Component.empty();
    protected Component note = Component.empty();
    protected Component primaryLabel = Component.empty();
    protected boolean closeButton = true;

    protected FoxPanelScreen(Component title) {
        super(title);
        this.title = title;
    }

    protected void relayout() {
        this.compact = this.width < 620 || this.height < 340;
        int inset = compact ? 12 : 24;
        this.panelX = inset;
        this.panelY = inset;
        this.panelW = Math.max(1, this.width - inset * 2);
        this.panelH = Math.max(1, this.height - inset * 2);
    }

    protected int toolRowY() {
        return panelY + (compact ? 46 : 66);
    }

    protected int toolSize() {
        return compact ? 18 : 22;
    }

    protected int bodyTop() {
        return panelY + (compact ? 76 : 100);
    }

    protected int bodyBottom() {
        return panelY + panelH - 26;
    }

    protected int bodyLeft() {
        return panelX + (compact ? 12 : 16);
    }

    protected int bodyRight() {
        return panelX + panelW - (compact ? 12 : 16);
    }

    protected int noteY() {
        return panelY + panelH - (compact ? 18 : 26);
    }

    protected int[] primaryRect() {
        int w = compact ? 120 : 160;
        int h = compact ? 18 : 22;
        return new int[]{panelX + panelW - w - (compact ? 12 : 16), panelY + panelH - h - 8, w, h};
    }

    /** Plate, title block, toolbar and footer. Call first in {@link #render}. */
    protected void drawPlate(GuiGraphicsExtractor g, int mouseX, int mouseY, List<Tool> tools) {
        hits.clear();
        FoxDraw.scrim(g, this.width, this.height, FoxPalette.BACKDROP);
        FoxDraw.fill(g, panelX, panelY, panelW, panelH, FoxPalette.PANEL);
        FoxDraw.outline(g, panelX, panelY, panelW, panelH, 0x14FFFFFF);

        FoxDraw.textScaled(g, this.font, title, panelX + (compact ? 12 : 16),
                panelY + (compact ? 6 : 9), compact ? 1.25f : 1.5f, FoxPalette.TEXT);
        if (!subtitle.getString().isEmpty()) {
            FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            subtitle.getString(), panelW - 80)), panelX + (compact ? 12 : 16),
                    panelY + (compact ? 22 : 27), FoxPalette.TEXT_SOFT);
        }
        if (closeButton) {
            int size = compact ? 12 : 14;
            int cx = panelX + panelW - size - (compact ? 12 : 14);
            int cy = panelY + (compact ? 8 : 10);
            boolean hover = inside(mouseX, mouseY, cx - 3, cy - 3, size + 6, size + 6);
            if (hover) {
                FoxDraw.fill(g, cx - 3, cy - 3, size + 6, size + 6, FoxPalette.SURFACE_3);
            }
            FoxDraw.icon(g, FoxIcon.X, cx, cy, size,
                    hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
            hit(cx - 3, cy - 3, size + 6, size + 6,
                    Component.translatable("gui.foxmodelloader.model_panel.close"), this::onClose);
        }

        if (tools != null && !tools.isEmpty()) {
            int size = toolSize();
            int x = bodyLeft();
            int y = toolRowY();
            for (Tool tool : tools) {
                if (tool.leadingGap()) {
                    x += GAP;
                }
                boolean hover = inside(mouseX, mouseY, x, y, size, size);
                FoxDraw.iconButton(g, tool.icon(), x, y, size, hover, tool.active());
                hit(x, y, size, size, tool.tooltip(), tool.action());
                x += size + 4;
            }
            FoxDraw.hline(g, bodyLeft(), toolRowY() + size + 8, bodyRight() - bodyLeft(),
                    FoxPalette.DIVIDER);
        }

        if (!note.getString().isEmpty()) {
            FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            note.getString(), bodyRight() - bodyLeft() - 150)), bodyLeft(), noteY(),
                    FoxPalette.TEXT_FAINT);
        }
        if (!primaryLabel.getString().isEmpty() && isPrimaryVisible()) {
            int[] rect = primaryRect();
            FoxDraw.primaryButton(g, this.font, primaryLabel, rect[0], rect[1], rect[2], rect[3],
                    inside(mouseX, mouseY, rect[0], rect[1], rect[2], rect[3]));
            hit(rect[0], rect[1], rect[2], rect[3], null, this::onPrimary);
        }
    }

    protected boolean isPrimaryVisible() {
        return true;
    }

    protected abstract void onPrimary();

    protected record Tool(FoxIcon icon, Component tooltip, Runnable action, boolean active,
                          boolean leadingGap) {
        public static Tool of(FoxIcon icon, Component tooltip, Runnable action) {
            return new Tool(icon, tooltip, action, false, false);
        }

        public static Tool active(FoxIcon icon, Component tooltip, Runnable action, boolean active) {
            return new Tool(icon, tooltip, action, active, false);
        }

        public static Tool gap(FoxIcon icon, Component tooltip, Runnable action) {
            return new Tool(icon, tooltip, action, false, true);
        }

        public static Tool separator() {
            return new Tool(null, null, () -> {
            }, false, true);
        }
    }
}
