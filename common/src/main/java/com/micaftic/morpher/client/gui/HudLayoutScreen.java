package com.micaftic.morpher.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.client.renderer.ModelPreviewRenderer;
import com.micaftic.morpher.client.renderer.preview.PaperDollLayout;
import com.micaftic.morpher.config.HudLayoutConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 通用 HUD 布局编辑器（设计板 22）：拖拽移动、右下角把手/滚轮无级缩放、右键拖动旋转、
 * Alt+R 重置。经典 HUD 与现代 HUD 各持有一份 {@link HudLayoutConfig}，本屏通过
 * {@link HudPreview} 回调预览对应渲染器，并把编辑结果写回自己的配置，互不干扰。
 *
 * <p>画布本体使用 {@link FoxPanelScreen} 的浮动面板外壳：左边是 650x320 的预览画布，
 * 预览模型按画布居中摆放并可拖动，边角 6x6 强调色方块只在悬停/拖拽时出现；右边一列是
 * 位置 X、位置 Y、缩放三个读数与“恢复默认”动作行。缩放读数以默认值（40）为 1.00 的
 * 倍率显示，配置里存的仍是 8..360 的原始值。</p>
 */
public final class HudLayoutScreen extends FoxPanelScreen {
    private static final float MIN_SCALE = 8.0f;
    private static final float MAX_SCALE = 360.0f;
    /** 默认布局（= 配置默认值），缩放读数以它为 1.00 的基准。 */
    private static final float DEFAULT_SCALE = 40.0f;
    private static final int DEFAULT_X = 10;
    private static final int DEFAULT_Y = 10;
    private static final int HANDLE = 6;

    private final Screen parent;
    private final HudLayoutConfig config;
    private final HudPreview preview;
    private int playerX;
    private int playerY;
    private float playerScale;
    private float playerYaw;
    private DragMode dragMode = DragMode.NONE;
    private double grabOffsetX;
    private double grabOffsetY;
    /** 面板/侧栏是否可见：隐藏后整屏都可用来摆放 HUD（奇形怪状的分辨率也能拖到任意角落）。 */
    private boolean chromeVisible = true;

    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;
    private int columnX;
    private int columnW;
    /** 配置里的锚点：X/Y 是相对该锚点的偏移，编辑器必须按同一套解析才不会"预览与实机错位"。 */
    private final PaperDollLayout.Anchor anchor;

    /** 预览回调：把编辑中的（未保存）布局值渲染到画布；返回是否成功绘制。 */
    @FunctionalInterface
    public interface HudPreview {
        boolean render(GuiGraphicsExtractor graphics, LocalPlayer player, float partialTick,
                       int screenWidth, int screenHeight, float x, float y, float scale, float yaw);
    }

    public HudLayoutScreen(Screen parent, Component title, HudLayoutConfig config, HudPreview preview) {
        super(title);
        this.parent = parent;
        this.config = config;
        this.preview = preview;
        this.playerX = config.getX();
        this.playerY = config.getY();
        this.playerScale = config.getScale();
        this.playerYaw = config.getYaw();
        this.anchor = anchorOf();
        this.subtitle = Component.translatable("gui.foxmodelloader.hud_layout.subtitle");
        this.note = Component.translatable("gui.foxmodelloader.hud_layout.note");
        this.primaryLabel = Component.translatable("gui.done");
    }

    /** 经典 HUD 预览：经经典路径绘制，直接落回画布坐标。 */
    public static HudPreview classicPreview() {
        return (graphics, player, partialTick, w, h, x, y, scale, yaw) -> {
            ModelPreviewRenderer.renderPlayerOverlay(graphics, player, x, y, scale, yaw, -500, partialTick, false);
            return true;
        };
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void init() {
        relayout();
        computeGeometry();
    }

    private void computeGeometry() {
        this.canvasX = bodyLeft();
        this.canvasY = bodyTop();
        int availableW = Math.max(1, bodyRight() - bodyLeft());
        this.columnW = Math.max(120, Math.min(204, availableW / 3));
        this.columnX = bodyRight() - columnW;
        this.canvasW = Math.max(140, Math.min(650, columnX - canvasX - 26));
        this.canvasH = Math.max(96, Math.min(320, bodyBottom() - canvasY));
    }

    private int boxW() {
        return Math.round(this.playerScale);
    }

    private int boxH() {
        return Math.round(this.playerScale * 2.0f);
    }

    /**
     * 真实屏幕坐标：与 HUD 渲染同一条解析（{@code PaperDollLayout.resolve}，锚点 + 偏移）。
     *
     * <p>旧实现把配置值当成"画布内的绝对坐标"，而实机按锚点解析——于是编辑器里拖到哪儿、
     * 实机就落在别处，只有恰好落在实机那块区域才能对上。现在两边共用同一个解析。</p>
     */
    private int drawnX() {
        return PaperDollLayout.resolve(anchor, this.width, this.height, this.playerX, this.playerY,
                boxW(), boxH()).x();
    }

    private int drawnY() {
        return PaperDollLayout.resolve(anchor, this.width, this.height, this.playerX, this.playerY,
                boxW(), boxH()).y();
    }

    private static PaperDollLayout.Anchor anchorOf() {
        try {
            return com.micaftic.morpher.config.ExtraPlayerRenderConfig.CLASSIC_HUD_ANCHOR != null
                    ? com.micaftic.morpher.config.ExtraPlayerRenderConfig.CLASSIC_HUD_ANCHOR.get()
                    : PaperDollLayout.Anchor.TOP_LEFT;
        } catch (Throwable ignored) {
            return PaperDollLayout.Anchor.TOP_LEFT;
        }
    }

    /** 把"想要的屏幕坐标"写回成配置里的锚点偏移（并夹在屏幕内）。 */
    private void applyScreenPosition(int x, int y) {
        int clampedX = Math.clamp(x, 0, Math.max(0, this.width - boxW()));
        int clampedY = Math.clamp(y, 0, Math.max(0, this.height - boxH()));
        PaperDollLayout.Position offset = PaperDollLayout.toOffset(anchor, this.width, this.height,
                clampedX, clampedY, boxW(), boxH());
        this.playerX = Math.max(0, offset.x());
        this.playerY = Math.max(0, offset.y());
    }

    private int rowTop() {
        return canvasY + 30;
    }

    private int actionY() {
        return canvasY + 130;
    }

    // ----------------------------------------------------------------- render

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        if (this.chromeVisible) {
            drawPlate(graphics, mouseX, mouseY, List.of(FoxPanelScreen.Tool.active(FoxIcon.EYE_OFF,
                    Component.translatable("gui.foxmodelloader.hud_layout.hide"), this::toggleChrome,
                    false)));
            drawGuides(graphics);
            drawColumn(graphics, mouseX, mouseY);
        } else {
            // 面板隐藏：整屏只剩小人框 + 顶部一条提示，方便在任意屏幕比例下把 HUD 拖到任意角落。
            hits.clear();
            drawCollapsedHint(graphics, mouseX, mouseY);
        }
        drawDoll(graphics, mouseX, mouseY, partialTick);
        super.extractRenderState(graphics);
        if (this.chromeVisible) {
            drawTooltip(graphics, mouseX, mouseY);
        }
    }

    /** 全屏参考线：屏幕边框 + 中线。HUD 可能落在任意屏幕比例的任何位置，画布不再限于中间那块。 */
    private void drawGuides(GuiGraphicsExtractor graphics) {
        FoxDraw.outline(graphics, 0, 0, this.width, this.height, FoxPalette.DIVIDER);
        FoxDraw.vline(graphics, this.width / 2, 1, this.height - 2, FoxPalette.DIVIDER);
        FoxDraw.hline(graphics, 1, this.height / 2, this.width - 2, FoxPalette.DIVIDER);
    }

    /** 面板收起后的提示条：点它或按 H 重新展开。 */
    private void drawCollapsedHint(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int w = 176;
        int h = 18;
        int x = (this.width - w) / 2;
        int y = 6;
        boolean hover = inside(mouseX, mouseY, x, y, w, h);
        FoxDraw.surface(graphics, x, y, w, h, FoxDraw.RADIUS_CONTROL,
                hover ? FoxPalette.SURFACE_3 : FoxPalette.FRAME_DENSE, 0x2AFFFFFF);
        FoxDraw.textCentered(graphics, this.font,
                Component.translatable("gui.foxmodelloader.hud_layout.show"), x + w / 2, y + 5,
                hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
        hit(x, y, w, h, Component.translatable("gui.foxmodelloader.hud_layout.show"), this::toggleChrome);
    }

    private void drawDoll(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = drawnX();
        int y = drawnY();
        int w = boxW();
        int h = boxH();
        boolean active = dragMode != DragMode.NONE || inside(mouseX, mouseY, x, y, w, h);
        FoxDraw.roundFill(graphics, x, y, w, h, FoxDraw.RADIUS_CARD,
                active ? 0x33F4F4F4 : 0x1FF4F4F4);
        FoxDraw.roundOutline(graphics, x, y, w, h, FoxDraw.RADIUS_CARD,
                active ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null) {
            this.preview.render(graphics, player, partialTick, this.width, this.height,
                    x, y, this.playerScale, this.playerYaw);
            FoxDraw.roundOutline(graphics, x, y, w, h, FoxDraw.RADIUS_CARD,
                    active ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        }

        if (active) {
            int[] xs = {x, x + w - HANDLE};
            int[] ys = {y, y + h - HANDLE};
            for (int cx : xs) {
                for (int cy : ys) {
                    FoxDraw.roundFill(graphics, cx, cy, HANDLE, HANDLE,
                            Math.max(1, HANDLE / 2), FoxPalette.ACCENT);
                }
            }
        }
    }

    private void toggleChrome() {
        this.chromeVisible = !this.chromeVisible;
    }

    private void drawColumn(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int top = rowTop();
        readout(graphics, "gui.foxmodelloader.hud_layout.pos_x", String.valueOf(this.playerX), top);
        readout(graphics, "gui.foxmodelloader.hud_layout.pos_y", String.valueOf(this.playerY), top + 30);
        readout(graphics, "gui.foxmodelloader.hud_layout.scale",
                "×" + String.format(Locale.ROOT, "%.2f", this.playerScale / DEFAULT_SCALE), top + 60);
        FoxDraw.text(graphics, this.font, Component.translatable("gui.foxmodelloader.hud_layout.yaw",
                Math.round(this.playerYaw)), columnX, top + 84, FoxPalette.TEXT_FAINT);

        int ax = columnX - 10;
        int aw = columnW + 10;
        boolean hover = inside(mouseX, mouseY, ax, actionY(), aw, 22);
        FoxDraw.surface(graphics, ax, actionY(), aw, 22, FoxDraw.RADIUS_CONTROL,
                hover ? FoxPalette.HOVER : FoxPalette.SURFACE_3, FoxPalette.OUTLINE);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.hud_layout.reset"), ax + 8, actionY() + 7,
                hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
        FoxDraw.icon(graphics, FoxIcon.ROTATE_CCW, ax + aw - 18, actionY() + 5, 12,
                hover ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
        hit(ax, actionY(), aw, 22, Component.translatable("gui.foxmodelloader.hud_layout.reset"),
                this::resetLayout);
    }

    private void readout(GuiGraphicsExtractor graphics, String labelKey, String value, int y) {
        FoxDraw.text(graphics, this.font, Component.translatable(labelKey), columnX, y,
                FoxPalette.TEXT_SOFT);
        FoxDraw.textRight(graphics, this.font, Component.literal(value), bodyRight(), y + 1,
                FoxPalette.TEXT);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean flag) {
        if (super.mouseClicked(event, flag)) {
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        int x = drawnX();
        int y = drawnY();
        int w = boxW();
        int h = boxH();
        boolean onHandle = Math.abs(mouseX - (x + w)) <= HANDLE * 2.0
                && Math.abs(mouseY - (y + h)) <= HANDLE * 2.0;
        boolean inBox = inside(mouseX, mouseY, x, y, w, h);
        if (button == InputConstants.MOUSE_BUTTON_LEFT && onHandle) {
            this.dragMode = DragMode.SCALE;
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && inBox) {
            this.dragMode = DragMode.MOVE;
            this.grabOffsetX = mouseX - x;
            this.grabOffsetY = mouseY - y;
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && !this.chromeVisible) {
            // 面板隐藏时整屏都是编辑区：点哪就把 HUD 放到哪，然后继续拖动。
            applyScreenPosition((int) Math.round(mouseX - w / 2.0), (int) Math.round(mouseY - h / 2.0));
            this.dragMode = DragMode.MOVE;
            this.grabOffsetX = w / 2.0;
            this.grabOffsetY = h / 2.0;
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && inBox) {
            this.dragMode = DragMode.YAW;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        switch (this.dragMode) {
            case MOVE -> {
                applyScreenPosition((int) Math.round(mouseX - this.grabOffsetX),
                        (int) Math.round(mouseY - this.grabOffsetY));
                return true;
            }
            case SCALE -> {
                int anchorX = drawnX();
                int anchorY = drawnY();
                float widthScale = (float) (mouseX - anchorX);
                float heightScale = (float) ((mouseY - anchorY) * 0.5);
                this.playerScale = Math.clamp(Math.min(widthScale, heightScale), MIN_SCALE, MAX_SCALE);
                applyScreenPosition(anchorX, anchorY);
                return true;
            }
            case YAW -> {
                this.playerYaw += (float) dragX * 2.0f;
                return true;
            }
            default -> {
                return super.mouseDragged(event, dragX, dragY);
            }
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.dragMode = DragMode.NONE;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, drawnX(), drawnY(), boxW(), boxH())) {
            int anchorX = drawnX();
            int anchorY = drawnY();
            float step = Math.max(0.5f, this.playerScale * 0.04f);
            this.playerScale = Math.clamp(this.playerScale + (float) scrollY * step, MIN_SCALE, MAX_SCALE);
            applyScreenPosition(anchorX, anchorY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int codepoint = Character.toLowerCase(event.codepoint());
        if (codepoint == 'r' && Minecraft.getInstance().hasAltDown()) {
            resetLayout();
            return true;
        }
        if (codepoint == 'h') {
            toggleChrome();
            return true;
        }
        return super.charTyped(event);
    }

    private void resetLayout() {
        this.playerX = DEFAULT_X;
        this.playerY = DEFAULT_Y;
        this.playerScale = DEFAULT_SCALE;
        this.playerYaw = 0.0f;
    }

    @Override
    protected void onPrimary() {
        onClose();
    }

    @Override
    public void onClose() {
        this.config.set(this.playerX, this.playerY, this.playerScale, this.playerYaw);
        this.config.save();
        if (this.minecraft != null) {
            com.micaftic.morpher.util.InputUtil.setScreen(this.parent);
        }
    }

    private enum DragMode {
        NONE,
        MOVE,
        SCALE,
        YAW
    }
}
