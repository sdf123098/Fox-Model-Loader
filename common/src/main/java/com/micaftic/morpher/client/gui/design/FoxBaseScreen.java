package com.micaftic.morpher.client.gui.design;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Hit testing, tooltips and scissor helpers shared by the full-screen shell ({@link FoxScreen})
 * and the floating editors ({@link FoxPanelScreen}).
 */
public abstract class FoxBaseScreen extends Screen {
    protected final List<Hit> hits = new ArrayList<>();

    private int scissorDepth;

    protected FoxBaseScreen(Component title) {
        super(title);
    }

    /** Public font accessor so helper classes in other packages can measure strings. */
    public net.minecraft.client.gui.Font font() {
        return this.font;
    }

    protected void hit(int x, int y, int w, int h, Component tooltip, Runnable action) {
        if (w > 0 && h > 0) {
            hits.add(new Hit(x, y, w, h, tooltip, action));
        }
    }

    protected void drawTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.tooltip() != null && !h.tooltip().getString().isEmpty()
                    && inside(mouseX, mouseY, h.x(), h.y(), h.w(), h.h())) {
                g.setTooltipForNextFrame(h.tooltip(), mouseX, mouseY);
                return;
            }
        }
    }

    protected void beginScroll(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.enableScissor(x, y, x + w, y + h);
        scissorDepth++;
    }

    protected void endScroll(GuiGraphicsExtractor g) {
        if (scissorDepth > 0) {
            g.disableScissor();
            scissorDepth--;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean flag) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mouseX = event.x();
            double mouseY = event.y();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (inside(mouseX, mouseY, h.x(), h.y(), h.w(), h.h())) {
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, flag);
    }

    protected static boolean inside(double px, double py, int x, int y, int w, int h) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    protected record Hit(int x, int y, int w, int h, Component tooltip, Runnable action) {
    }
}
