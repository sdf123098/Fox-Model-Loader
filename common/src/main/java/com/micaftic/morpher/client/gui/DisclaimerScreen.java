package com.micaftic.morpher.client.gui;

import java.util.List;

import com.micaftic.morpher.client.gui.design.FoxBaseScreen;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxShell;
import com.micaftic.morpher.config.GeneralConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * 首次使用说明（设计板 24）：沿用主界面同款全屏外框（8px 内衬、页头、页脚），但正文是
 * 一张自己的说明卡而不是标签页——因为本屏是模型面板的闸门，进入之前不提供任何标签导航。
 *
 * <p>左栏是“阅读使用说明”的要点，右栏保留既有的使用条款全文；右下角主按钮就是接受动作，
 * 与旧复选框同一语义：只有按下它才会把 {@code DisclaimerShow} 置为 false 并进入模型面板，
 * 按 Esc 直接回到游戏，闸门保持原状。</p>
 */
public class DisclaimerScreen extends FoxBaseScreen {
    private static final int CARD_INSET = 16;
    /** 要点段落，顺序即阅读顺序。 */
    private static final List<String> BODY_KEYS = List.of(
            "gui.foxmodelloader.disclaimer.body.local",
            "gui.foxmodelloader.disclaimer.body.render",
            "gui.foxmodelloader.disclaimer.body.hud",
            "gui.foxmodelloader.disclaimer.body.licence",
            "gui.foxmodelloader.disclaimer.body.esc");

    private final Component heading;
    private FoxShell shell;
    private int cardX;
    private int cardY;
    private int cardW;
    private int cardH;
    private int primaryX;
    private int primaryY;
    private int primaryW;
    private int primaryH;

    public DisclaimerScreen() {
        this(Component.translatable("gui.foxmodelloader.disclaimer.title"));
    }

    private DisclaimerScreen(Component heading) {
        super(heading);
        this.heading = heading;
    }

    @Override
    public void init() {
        this.shell = FoxShell.of(this.width, this.height);
        this.cardX = this.shell.contentX;
        this.cardY = this.shell.bodyTop;
        this.cardW = this.shell.contentW;
        this.cardH = Math.min(300, Math.max(80, this.shell.bodyBottom - this.cardY));
        this.primaryW = this.shell.compact ? 120 : 160;
        this.primaryH = this.shell.compact ? 18 : 22;
        this.primaryX = this.shell.rightEdge - this.primaryW;
        this.primaryY = this.shell.footerY - 12;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        drawFrame(graphics);
        drawCard(graphics);
        drawPrimary(graphics, mouseX, mouseY);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        drawTooltip(graphics, mouseX, mouseY);
    }

    private void drawFrame(GuiGraphicsExtractor graphics) {
        FoxDraw.scrim(graphics, this.width, this.height, FoxPalette.BACKDROP);
        FoxDraw.fill(graphics, shell.frameX, shell.frameY, shell.frameW, shell.frameH,
                FoxPalette.FRAME);
        FoxDraw.outline(graphics, shell.frameX, shell.frameY, shell.frameW, shell.frameH,
                0x0DFFFFFF);
        float scale = shell.compact ? 1.25f : 1.5f;
        FoxDraw.textScaled(graphics, this.font, this.heading, shell.titleX, shell.titleY, scale,
                FoxPalette.TEXT);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.disclaimer.subtitle"), shell.titleX,
                shell.titleY + Math.round(9.0f * scale) + 6, FoxPalette.TEXT_SOFT);
        FoxDraw.hline(graphics, shell.contentX, shell.footerY - 7, shell.contentW,
                FoxPalette.DIVIDER);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.disclaimer.note"), shell.contentX,
                shell.footerY, FoxPalette.TEXT_FAINT);
    }

    private void drawCard(GuiGraphicsExtractor graphics) {
        FoxDraw.fill(graphics, cardX, cardY, cardW, cardH, FoxPalette.SURFACE_1);
        FoxDraw.outline(graphics, cardX, cardY, cardW, cardH, FoxPalette.OUTLINE);

        int innerX = cardX + CARD_INSET;
        int innerY = cardY + 17;
        int gap = 24;
        int leftW = Math.max(160, (cardW - CARD_INSET * 2 - gap) * 55 / 100);
        int rightX = innerX + leftW + gap;
        int rightW = Math.max(120, cardX + cardW - CARD_INSET - rightX);

        beginScroll(graphics, innerX - 2, innerY - 2, leftW + 4, cardH - 26);
        FoxDraw.textScaled(graphics, this.font,
                Component.translatable("gui.foxmodelloader.disclaimer.heading"), innerX, innerY,
                1.5f, FoxPalette.TEXT);
        int y = innerY + 24;
        for (String key : BODY_KEYS) {
            for (String line : FoxDraw.wrap(this.font, Component.translatable(key).getString(),
                    leftW, 4)) {
                FoxDraw.text(graphics, this.font, line, innerX, y, FoxPalette.TEXT_SOFT);
                y += 11;
            }
            y += 4;
        }
        endScroll(graphics);

        // 右栏：既有使用条款全文，超高时裁掉而不是压到卡片外。
        beginScroll(graphics, rightX - 4, innerY - 2, rightW + 8, cardH - 28);
        int termsY = innerY;
        for (String line : FoxDraw.wrap(this.font,
                Component.translatable("gui.foxmodelloader.disclaimer.text").getString(),
                rightW, 80)) {
            FoxDraw.text(graphics, this.font, line, rightX, termsY, FoxPalette.TEXT_FAINT);
            termsY += 10;
        }
        endScroll(graphics);
    }

    private void drawPrimary(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean hover = inside(mouseX, mouseY, primaryX, primaryY, primaryW, primaryH);
        FoxDraw.primaryButton(graphics, this.font,
                Component.translatable("gui.foxmodelloader.disclaimer.accept"), primaryX, primaryY,
                primaryW, primaryH, hover);
        hit(primaryX, primaryY, primaryW, primaryH,
                Component.translatable("gui.foxmodelloader.disclaimer.accept"), this::accept);
    }

    /** 接受条款：写入门禁标记并进入模型面板（旧复选框的语义）。 */
    private void accept() {
        GeneralConfig.DISCLAIMER_SHOW.set(false);
        GeneralConfig.DISCLAIMER_SHOW.save();
        Minecraft minecraft = Minecraft.getInstance();
        com.micaftic.morpher.util.InputUtil.setScreen(new ModernPlayerModelScreen());
    }
}
