package com.micaftic.morpher.client.gui.design;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Shared chrome for the tabbed Fox screens: shell, icon rail, header, footer.
 *
 * <p>Boards 01-06 and 11-18 and 24-28 use this frame. The floating editors (boards 07 and 19-23)
 * use {@link FoxPanelScreen} instead.</p>
 *
 * <p>Subclasses draw their body between {@link #contentTop()} and {@link #contentBottom()} and
 * register clickable regions with {@link #hit(int, int, int, int, Component, Runnable)}.</p>
 */
public abstract class FoxScreen extends FoxBaseScreen {
    protected FoxShell shell;
    protected Component footerLeft = Component.empty();
    protected Component footerCenter = Component.empty();
    protected Component footerRight = Component.empty();
    protected Component statusRight = Component.empty();
    /** Scissor region opened by {@link #beginScroll}; used to offset hit testing inside lists. */
    private int scrollShift;

    protected FoxScreen(Component title) {
        super(title);
    }

    protected void relayout() {
        this.shell = FoxShell.of(this.width, this.height);
    }

    public FoxShell shell() {
        return shell;
    }

    protected int contentTop() {
        return shell.bodyTop;
    }

    protected int contentBottom() {
        return shell.bodyBottom;
    }

    protected int contentLeft() {
        return shell.contentX;
    }

    protected int contentRight() {
        return shell.rightEdge;
    }

    protected abstract FoxTab activeTab();

    /** Backdrop, shell, rail and header. Call first in {@link #render}. */
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, Component title,
                              Component meta) {
        hits.clear();
        FoxDraw.scrim(g, this.width, this.height, FoxPalette.BACKDROP);
        int radius = FoxDraw.radius(shell.scale, FoxDraw.RADIUS_SHELL);
        FoxDraw.surface(g, shell.frameX, shell.frameY, shell.frameW, shell.frameH, radius,
                FoxPalette.FRAME, 0x14FFFFFF);
        drawRail(g, mouseX, mouseY);
        drawHeader(g, title, meta);
    }

    private void drawRail(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // 左上角品牌图标（设计稿 01）：圆角矩形贴片，不再是直角方块。
        int[] brand = shell.brandSlot();
        FoxDraw.brandTile(g, brand[0], brand[1], brand[2], brand[3],
                FoxDraw.radius(shell.scale, FoxDraw.RADIUS_CONTROL),
                inside(mouseX, mouseY, brand[0], brand[1], brand[2], brand[3]));
        FoxTab active = activeTab();
        FoxTab[] tabs = FoxTab.values();
        int pillRadius = FoxDraw.radius(shell.scale, FoxDraw.RADIUS_CARD);
        for (int i = 0; i < tabs.length; i++) {
            FoxTab tab = tabs[i];
            int[] slot = shell.navSlot(i);
            boolean selected = tab == active;
            boolean hover = inside(mouseX, mouseY, slot[0], slot[1], slot[2], slot[3]);
            if (selected) {
                FoxDraw.roundFill(g, slot[0], slot[1] + 2, 2, slot[3] - 4, 1, FoxPalette.ACCENT);
                FoxDraw.roundFill(g, slot[0] + 2, slot[1], slot[2] - 2, slot[3], pillRadius,
                        FoxPalette.SURFACE_2);
            } else if (hover) {
                FoxDraw.roundFill(g, slot[0] + 2, slot[1], slot[2] - 2, slot[3], pillRadius,
                        FoxPalette.SURFACE_1);
            }
            int iconSize = shell.iconSize();
            FoxDraw.iconCentered(g, tab.icon, slot[0], slot[1], slot[2], slot[3], iconSize,
                    selected ? FoxPalette.ACCENT : hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
            hit(slot[0], slot[1], slot[2], slot[3], tab.tooltip(), () -> openTab(tab));
        }
        int[] bottom = shell.navBottomSlot();
        boolean bottomHover = inside(mouseX, mouseY, bottom[0], bottom[1], bottom[2], bottom[3]);
        if (bottomHover) {
            FoxDraw.roundFill(g, bottom[0] + 2, bottom[1], bottom[2] - 2, bottom[3], pillRadius,
                    FoxPalette.SURFACE_1);
        }
        FoxDraw.iconCentered(g, FoxIcon.LOG_OUT, bottom[0], bottom[1], bottom[2], bottom[3],
                shell.iconSize(), bottomHover ? FoxPalette.TEXT : FoxPalette.TEXT_FAINT);
        hit(bottom[0], bottom[1], bottom[2], bottom[3],
                Component.translatable("gui.foxmodelloader.model_panel.leave"), this::onClose);
    }

    private void drawHeader(GuiGraphicsExtractor g, Component title, Component meta) {
        float scale = shell.titleTextScale;
        FoxDraw.textScaled(g, this.font, title, shell.titleX, shell.titleY, scale, FoxPalette.TEXT);
        int titleWidth = Math.round(this.font.width(title) * scale);
        if (meta != null && !meta.getString().isEmpty()) {
            FoxDraw.text(g, this.font, Component.literal(
                            FoxDraw.ellipsize(this.font, meta.getString(),
                                    Math.max(40, shell.contentW - titleWidth - 160))),
                    shell.titleX + titleWidth + 16, shell.metaY, FoxPalette.TEXT_SOFT);
        }
        if (statusRight != null && !statusRight.getString().isEmpty()) {
            FoxDraw.textRight(g, this.font, statusRight, shell.rightEdge, shell.metaY,
                    FoxPalette.TEXT_SOFT);
        }
    }

    protected void drawFooter(GuiGraphicsExtractor g) {
        // 设计稿的页脚没有分隔线：靠字重与留白分层即可（辅助线越少越干净）。
        if (footerLeft != null && !footerLeft.getString().isEmpty()) {
            FoxDraw.text(g, this.font, footerLeft, shell.contentX, shell.footerY,
                    FoxPalette.TEXT_SOFT);
        }
        if (footerCenter != null && !footerCenter.getString().isEmpty()) {
            FoxDraw.textCentered(g, this.font, footerCenter,
                    shell.contentX + shell.contentW / 2, shell.footerY, FoxPalette.TEXT_SOFT);
        }
        if (footerRight != null && !footerRight.getString().isEmpty()) {
            FoxDraw.textRight(g, this.font, footerRight, shell.rightEdge, shell.footerY,
                    FoxPalette.TEXT_SOFT);
        }
    }

    // --------------------------------------------------------------- scrolling

    protected void beginScroll(GuiGraphicsExtractor g, int x, int y, int w, int h, int shift) {
        super.beginScroll(g, x, y, w, h);
        scrollShift = shift;
        if (shift != 0) {
            g.pose().pushMatrix();
            g.pose().translate(0.0f, -shift);
        }
    }

    protected void endScroll(GuiGraphicsExtractor g, int shift) {
        if (shift != 0) {
            g.pose().popMatrix();
        }
        super.endScroll(g);
        scrollShift = 0;
    }

    protected int scrollShift() {
        return scrollShift;
    }

    protected abstract void openTab(FoxTab tab);
}
