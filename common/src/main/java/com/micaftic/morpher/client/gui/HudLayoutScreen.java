package com.micaftic.morpher.client.gui;

import java.util.List;
import java.util.Locale;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.client.renderer.ModelPreviewRenderer;
import com.micaftic.morpher.client.renderer.preview.PaperDollLayout;
import com.micaftic.morpher.config.HudLayoutConfig;
import com.micaftic.morpher.util.InputUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 通用 HUD 布局编辑器（设计板 22）：拖拽移动、右下角把手/滚轮无级缩放、右键拖动旋转、
 * Alt+R 重置、H 隐藏/显示面板以便在全屏任意分辨率角落摆位。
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
        boolean render(GuiGraphics graphics, LocalPlayer player, float partialTick,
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
        int clampedX = Mth.clamp(x, 0, Math.max(0, this.width - boxW()));
        int clampedY = Mth.clamp(y, 0, Math.max(0, this.height - boxH()));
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.chromeVisible) {
            drawPlate(graphics, mouseX, mouseY, List.of(Tool.active(FoxIcon.EYE_OFF,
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
        super.render(graphics, mouseX, mouseY, partialTick);
        if (this.chromeVisible) {
            drawTooltip(graphics, mouseX, mouseY);
        }
    }

    /** 全屏参考线：屏幕边框 + 中线。HUD 可能落在任意屏幕比例的任何位置，画布不再限于中间那块。 */
    private void drawGuides(GuiGraphics graphics) {
        FoxDraw.outline(graphics, 0, 0, this.width, this.height, FoxPalette.DIVIDER);
        FoxDraw.vline(graphics, this.width / 2, 1, this.height - 2, FoxPalette.DIVIDER);
        FoxDraw.hline(graphics, 1, this.height / 2, this.width - 2, FoxPalette.DIVIDER);
    }

    /** 面板收起后的提示条：点它或按 H 重新展开。 */
    private void drawCollapsedHint(GuiGraphics graphics, int mouseX, int mouseY) {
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

    private void drawDoll(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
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

    private void drawColumn(GuiGraphics graphics, int mouseX, int mouseY) {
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

    private void readout(GuiGraphics graphics, String labelKey, String value, int y) {
        FoxDraw.text(graphics, this.font, Component.translatable(labelKey), columnX, y,
                FoxPalette.TEXT_SOFT);
        FoxDraw.textRight(graphics, this.font, Component.literal(value), bodyRight(), y + 1,
                FoxPalette.TEXT);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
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
        if (button == 0 && !this.chromeVisible) {
            // 面板隐藏时整屏都是编辑区：点哪就把 HUD 放到哪，然后继续拖动。
            applyScreenPosition((int) Math.round(mouseX - w / 2.0), (int) Math.round(mouseY - h / 2.0));
            this.dragMode = DragMode.MOVE;
            this.grabOffsetX = w / 2.0;
            this.grabOffsetY = h / 2.0;
            return true;
        }
        if (button == 1 && inBox) {
            this.dragMode = DragMode.YAW;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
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
                this.playerScale = Mth.clamp(Math.min(widthScale, heightScale), MIN_SCALE, MAX_SCALE);
                applyScreenPosition(anchorX, anchorY);
                return true;
            }
            case YAW -> {
                this.playerYaw += (float) dragX * 2.0f;
                return true;
            }
            default -> {
                return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            }
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.dragMode = DragMode.NONE;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, drawnX(), drawnY(), boxW(), boxH())) {
            int anchorX = drawnX();
            int anchorY = drawnY();
            float step = Math.max(0.5f, this.playerScale * 0.04f);
            this.playerScale = Mth.clamp(this.playerScale + (float) scrollY * step, MIN_SCALE, MAX_SCALE);
            applyScreenPosition(anchorX, anchorY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        char lower = Character.toLowerCase(codePoint);
        if (lower == 'r' && hasAltDown()) {
            resetLayout();
            return true;
        }
        if (lower == 'h') {
            toggleChrome();
            return true;
        }
        return super.charTyped(codePoint, modifiers);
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
            InputUtil.setScreen(this.parent);
        }
    }

    private enum DragMode {
        NONE,
        MOVE,
        SCALE,
        YAW
    }
}
