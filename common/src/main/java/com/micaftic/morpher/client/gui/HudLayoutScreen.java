package com.micaftic.morpher.client.gui;

import java.util.List;
import java.util.Locale;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.client.renderer.ModelPreviewRenderer;
import com.micaftic.morpher.client.renderer.modernhud.ModernHudRenderer;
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
    private static final int CANVAS_FILL = 0x66151515;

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

    private int canvasX;
    private int canvasY;
    private int canvasW;
    private int canvasH;
    private int columnX;
    private int columnW;
    private int viewX;
    private int viewY;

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

    /** 现代 HUD 预览：经现代 HUD 独立管线（FBO + 合成）绘制。 */
    public static HudPreview modernPreview() {
        return ModernHudRenderer::renderAt;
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
        recentreView();
    }

    /** 预览按画布居中；偏移只取决于当时的几何与坐标，拖动时按 1:1 写回真实坐标。 */
    private void recentreView() {
        this.viewX = canvasX + (canvasW - boxW()) / 2 - this.playerX;
        this.viewY = canvasY + (canvasH - boxH()) / 2 - this.playerY;
    }

    private int boxW() {
        return Math.round(this.playerScale);
    }

    private int boxH() {
        return Math.round(this.playerScale * 2.0f);
    }

    private int drawnX() {
        return viewX + this.playerX;
    }

    private int drawnY() {
        return viewY + this.playerY;
    }

    private int rowTop() {
        return canvasY + 30;
    }

    private int actionY() {
        return canvasY + 130;
    }

    // ----------------------------------------------------------------- render

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawPlate(graphics, mouseX, mouseY, List.of());
        drawCanvas(graphics, mouseX, mouseY, partialTick);
        drawColumn(graphics, mouseX, mouseY);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        drawTooltip(graphics, mouseX, mouseY);
    }

    private void drawCanvas(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        FoxDraw.fill(graphics, canvasX, canvasY, canvasW, canvasH, CANVAS_FILL);
        FoxDraw.outline(graphics, canvasX, canvasY, canvasW, canvasH, FoxPalette.OUTLINE);
        // 中性辅助线：中线 + 四等分线，不含任何强调色。
        int midX = canvasX + canvasW / 2;
        int midY = canvasY + canvasH / 2;
        FoxDraw.vline(graphics, midX, canvasY + 1, canvasH - 2, FoxPalette.DIVIDER);
        FoxDraw.hline(graphics, canvasX + 1, midY, canvasW - 2, FoxPalette.DIVIDER);
        for (int i = 1; i <= 3; i++) {
            FoxDraw.vline(graphics, canvasX + canvasW * i / 4, canvasY + 1, canvasH - 2,
                    FoxPalette.SURFACE_2);
            FoxDraw.hline(graphics, canvasX + 1, canvasY + canvasH * i / 4, canvasW - 2,
                    FoxPalette.SURFACE_2);
        }

        int x = drawnX();
        int y = drawnY();
        int w = boxW();
        int h = boxH();
        boolean active = dragMode != DragMode.NONE || inside(mouseX, mouseY, x, y, w, h);
        FoxDraw.fill(graphics, x, y, w, h, active ? 0x1AF4F4F4 : 0x12F4F4F4);
        FoxDraw.outline(graphics, x, y, w, h, active ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null) {
            // 预览渲染器（尤其现代 HUD 的 FBO 路径）不能被 GUI 裁剪区影响，因此不套 scissor，
            // 而是在预览之后补画一次画布边框，保证画布边界始终可读。
            this.preview.render(graphics, player, partialTick, this.width, this.height,
                    x, y, this.playerScale, this.playerYaw);
            FoxDraw.outline(graphics, canvasX, canvasY, canvasW, canvasH, FoxPalette.OUTLINE);
        }

        if (active) {
            int[] xs = {x, x + w - HANDLE};
            int[] ys = {y, y + h - HANDLE};
            for (int cx : xs) {
                for (int cy : ys) {
                    FoxDraw.fill(graphics, cx, cy, HANDLE, HANDLE, FoxPalette.ACCENT);
                }
            }
        }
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
        FoxDraw.roundFill(graphics, ax, actionY(), aw, 22, 3,
                hover ? FoxPalette.HOVER : FoxPalette.SURFACE_3);
        FoxDraw.outline(graphics, ax, actionY(), aw, 22, FoxPalette.OUTLINE);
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
        if (button == 0 && onHandle) {
            this.dragMode = DragMode.SCALE;
            return true;
        }
        if (button == 0 && inBox) {
            this.dragMode = DragMode.MOVE;
            this.grabOffsetX = mouseX - x;
            this.grabOffsetY = mouseY - y;
            return true;
        }
        if (button == 1 && inBox) {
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
                this.playerX = clampX((int) Math.round(mouseX - this.grabOffsetX - viewX));
                this.playerY = clampY((int) Math.round(mouseY - this.grabOffsetY - viewY));
                return true;
            }
            case SCALE -> {
                float widthScale = (float) (mouseX - drawnX());
                float heightScale = (float) ((mouseY - drawnY()) * 0.5);
                this.playerScale = Mth.clamp(Math.min(widthScale, heightScale), MIN_SCALE, MAX_SCALE);
                this.playerX = clampX(this.playerX);
                this.playerY = clampY(this.playerY);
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
            float step = Math.max(0.5f, this.playerScale * 0.04f);
            this.playerScale = Mth.clamp(this.playerScale + (float) scrollY * step, MIN_SCALE, MAX_SCALE);
            this.playerX = clampX(this.playerX);
            this.playerY = clampY(this.playerY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (Character.toLowerCase(event.codepoint()) == 'r' && Minecraft.getInstance().hasAltDown()) {
            resetLayout();
            return true;
        }
        return super.charTyped(event);
    }

    /** 把预览框限制在画布内（写回配置的坐标始终非负）。 */
    private int clampX(int value) {
        int low = Math.max(0, canvasX + 2 - viewX);
        int high = Math.max(low, canvasX + canvasW - boxW() - 2 - viewX);
        return Mth.clamp(value, low, high);
    }

    private int clampY(int value) {
        int low = Math.max(0, canvasY + 2 - viewY);
        int high = Math.max(low, canvasY + canvasH - boxH() - 2 - viewY);
        return Mth.clamp(value, low, high);
    }

    private void resetLayout() {
        this.playerX = DEFAULT_X;
        this.playerY = DEFAULT_Y;
        this.playerScale = DEFAULT_SCALE;
        this.playerYaw = 0.0f;
        // 默认值写回后把预览重新摆到画布中央，读数仍是真正的默认坐标。
        recentreView();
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
