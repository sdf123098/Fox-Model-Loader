package com.micaftic.morpher.core.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.common.collect.Lists;
import com.micaftic.morpher.capability.PlayerCapability;
import com.micaftic.morpher.client.animation.custom.CustomRouletteLayout;
import com.micaftic.morpher.client.animation.custom.CustomRouletteStore;
import com.micaftic.morpher.client.event.AnimationLockEvent;
import com.micaftic.morpher.client.gui.CustomRouletteEditorScreen;
import com.micaftic.morpher.client.gui.ModelMetadataPresenter;
import com.micaftic.morpher.client.gui.TargetActionSelectionScreen;
import com.micaftic.morpher.client.gui.custom.ExtraAnimationButtons;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.client.input.AnimationRouletteKey;
import com.micaftic.morpher.client.input.ExtraAnimationKey;
import com.micaftic.morpher.client.model.ModelAssembly;
import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.core.api.client.KeyMappingFactory;
import com.micaftic.morpher.core.gpu.Pie;
import com.micaftic.morpher.geckolib3.core.AnimatableEntity;
import com.micaftic.morpher.geckolib3.core.molang.util.StringPool;
import com.micaftic.morpher.network.NetworkHandler;
import com.micaftic.morpher.network.message.C2SPlayAnimationPacket;
import com.micaftic.morpher.util.AnimationRouletteDebugLog;
import com.micaftic.morpher.util.data.OrderedStringMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.MutablePair;
import org.apache.commons.lang3.tuple.Pair;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Unified animation roulette - single screen for all four Fox Model Loader
 * subprojects. Replaces the old Classic and Modern roulettes.
 *
 * <p>The chrome follows board 19 of the UI design (floating plate, three-icon
 * toolbar, footer note plus an "edit roulette" action) and is rendered by
 * {@link FoxPanelScreen}; the wheel itself keeps the GPU pie ring from
 * {@link Pie} and the geometry of {@link RouletteTheme}. Behaviour is unchanged:
 * model-aware custom layouts, the navigation stack, gear sub-screens,
 * pagination and the key-binding hint all still run through this class.</p>
 *
 * <p>Board 21 (roulette settings) lives in the nested {@link RouletteSettingsPanel}
 * so both boards share the wheel's state.</p>
 */
public class UnifiedRouletteScreen extends FoxPanelScreen {

    private static final LinkedList<Pair<String, Integer>> navigationStack = Lists.newLinkedList();
    private static String lastModelId = StringPool.EMPTY;

    // Board 19 wheel palette. Geometry still comes from RouletteTheme; the colours are the
    // Fox tokens so the wheel matches the panel behind it.
    private static final int SLICE_IDLE = 0x1EF4F4F4;
    private static final int SLICE_HOVER = 0x4DFF6FA8;
    private static final int SLICE_SUBMENU = 0x24FF6FA8;
    private static final int SLICE_SUBMENU_HOVER = 0x5EFF6FA8;
    private static final int SLICE_EMPTY = 0x0AF4F4F4;
    private static final int SLICE_RIM = 0x1AF4F4F4;
    private static final int CENTER_FILL = 0x2EF4F4F4;
    private static final int PAGE_FILL = 0x0EF4F4F4;
    private static final int PAGE_FILL_DISABLED = 0x06F4F4F4;
    private static final int PAGE_FILL_HOVER = 0x26FF6FA8;

    /** Breadcrumb row below the wheel, in wheel-local pixels. */
    private static final int BREADCRUMB_OFFSET_Y = 156;
    private static final int BREADCRUMB_HIT_H = 12;

    // ---- Custom roulette layout (persistent across screen rebuilds) ----
    private static OrderedStringMap<String, String> customRootProperties = null;
    private static Map<String, OrderedStringMap<String, String>> customClassifyMap = null;
    private static Map<String, Integer> customOriginalIndexMap = new HashMap<>();
    private static Map<String, String> customOriginalCategoryMap = new HashMap<>();
    private static boolean usingCustomLayout = false;

    private int centerX;
    private int centerY;
    private float layoutScale = 1.0f;

    private int hoveredIndex = -1;
    private int hoveredGearIndex = -1;

    private Pair<String, Integer> currentNavEntry;

    private final String modelId;
    private final OrderedStringMap<String, String> currentProperties;
    private final Map<String, ExtraAnimationButtons> renderGroups;
    private final Map<String, OrderedStringMap<String, String>> textProperties;
    private final AnimatableEntity<?> animatableModel;
    private final ModelAssembly renderContext;

    public UnifiedRouletteScreen(String modelId, ModelAssembly modelAssembly, AnimatableEntity<?> animatable) {
        super(Component.translatable("gui.foxmodelloader.roulette.panel.title",
                modelId == null ? StringPool.EMPTY : modelId));
        this.modelId = modelId == null ? StringPool.EMPTY : modelId;
        this.renderContext = modelAssembly;
        this.animatableModel = animatable;

        OrderedStringMap<String, String> customRoot = null;
        Map<String, OrderedStringMap<String, String>> customClassify = null;

        if (!lastModelId.equals(this.modelId)) {
            navigationStack.clear();
            lastModelId = this.modelId;
            if (GeneralConfig.ROULETTE_CONTENT_MODE.get() == GeneralConfig.RouletteContentMode.CUSTOM) {
                CustomRouletteLayout layout = CustomRouletteStore.load(this.modelId);
                if (layout != null) {
                    usingCustomLayout = true;
                    customRoot = CustomRouletteStore.buildRootMap(layout);
                    customClassify = CustomRouletteStore.buildClassifyMap(layout);
                    customOriginalIndexMap = CustomRouletteStore.buildIndexMap(layout);
                    customOriginalCategoryMap = CustomRouletteStore.buildCategoryMap(layout);
                    customRootProperties = customRoot;
                    customClassifyMap = customClassify;
                } else {
                    resetCustomState();
                }
            } else {
                resetCustomState();
            }
        } else if (usingCustomLayout) {
            customRoot = customRootProperties;
            customClassify = customClassifyMap;
        }

        this.textProperties = customClassify != null
                ? customClassify
                : modelAssembly.getModelData().getModelProperties().getExtraAnimationClassify();
        this.renderGroups = modelAssembly.getModelData().getModelProperties().getExtraAnimationButtons();
        if (navigationStack.isEmpty()) navigationStack.add(MutablePair.of(StringPool.EMPTY, 0));
        this.currentNavEntry = navigationStack.peekLast();
        if (this.textProperties.containsKey(this.currentNavEntry.getLeft())) {
            this.currentProperties = this.textProperties.get(this.currentNavEntry.getLeft());
        } else {
            this.currentProperties = customRoot != null
                    ? customRoot
                    : modelAssembly.getModelData().getModelProperties().getExtraAnimation();
            navigationStack.clear();
            navigationStack.add(MutablePair.of(StringPool.EMPTY, this.currentNavEntry.getRight()));
            this.currentNavEntry = navigationStack.peekLast();
        }
    }

    private static void resetCustomState() {
        usingCustomLayout = false;
        customRootProperties = null;
        customClassifyMap = null;
        customOriginalIndexMap.clear();
        customOriginalCategoryMap.clear();
    }

    /**
     * Drops the cached layout decision so the next roulette reads
     * {@code RouletteContentMode} and the on-disk custom layout again. Called by
     * the settings panel after the content mode or the saved layout changes.
     */
    public static void invalidateLayoutCache() {
        lastModelId = StringPool.EMPTY;
        resetCustomState();
    }

    /**
     * Seed the navigation stack so the next opened roulette starts in
     * the given submenu. Used by {@link ExtraAnimationKey} when a hot
     * key targets a {@code "#submenu"} slot.
     */
    public static void setInitialSubmenu(String submenuKey) {
        navigationStack.clear();
        navigationStack.add(MutablePair.of(StringPool.EMPTY, 0));
        if (submenuKey != null && !submenuKey.isEmpty()) {
            navigationStack.addLast(MutablePair.of(submenuKey, 0));
        }
    }

    @Override
    protected void init() {
        relayout();
        this.centerX = this.width / 2;
        this.centerY = this.height / 2;
        this.layoutScale = computeLayoutScale();
        if (currentNavEntry.getRight() >= pageCount()) currentNavEntry.setValue(0);
        this.title = Component.translatable("gui.foxmodelloader.roulette.panel.title", modelId);
        this.subtitle = Component.translatable("gui.foxmodelloader.roulette.panel.subtitle", targetName(),
                pathText());
        this.note = Component.translatable("gui.foxmodelloader.roulette.panel.note");
        this.primaryLabel = Component.translatable("gui.foxmodelloader.roulette.edit_action");
    }

    /**
     * Uniform scale (&lt;= 1) that shrinks the fixed-size wheel so it fits the
     * current GUI-scaled screen. Keeps the roulette from overflowing at high
     * vanilla GUI Scale or on small resolutions.
     */
    private float computeLayoutScale() {
        return Math.min(1.0f, Math.min(
                (float) this.width / RouletteTheme.DESIGN_WIDTH,
                (float) this.height / RouletteTheme.DESIGN_HEIGHT));
    }

    /** Convert a raw (screen) mouse coordinate into the wheel's unscaled logical space. */
    private int logicalMouseX(double mouseX) {
        return (int) Math.round(centerX + (mouseX - centerX) / layoutScale);
    }

    private int logicalMouseY(double mouseY) {
        return (int) Math.round(centerY + (mouseY - centerY) / layoutScale);
    }

    /** Register a hit rectangle given in wheel-local pixels into screen space. */
    private void hitLogical(int x, int y, int w, int h, Component tooltip, Runnable action) {
        int sx = Math.round(centerX + (x - centerX) * layoutScale);
        int sy = Math.round(centerY + (y - centerY) * layoutScale);
        hit(sx, sy, Math.max(1, Math.round(w * layoutScale)), Math.max(1, Math.round(h * layoutScale)),
                tooltip, action);
    }

    // ---- Layout helpers ----------------------------------------------------

    private int pageCount() {
        return Math.max(1, (currentProperties.size() + 7) / 8);
    }

    private int page() {
        return currentNavEntry.getRight();
    }

    private float sliceStartOffset() {
        return -Pie.tau / 16.0f;
    }

    private String segmentLabel(int index) {
        String raw = navigationStack.get(index).getLeft();
        return StringUtils.isBlank(raw)
                ? Component.translatable("gui.foxmodelloader.roulette.path.root").getString()
                : raw;
    }

    private String pathText() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < navigationStack.size(); i++) {
            if (i > 0) builder.append(" > ");
            builder.append(segmentLabel(i));
        }
        return builder.toString();
    }

    private Component targetName() {
        Entity entity = animatableModel == null ? null : animatableModel.getEntity();
        return entity == null ? Component.literal("—") : entity.getDisplayName();
    }

    private static Component contentModeLabel() {
        GeneralConfig.RouletteContentMode mode = enumValue(GeneralConfig.ROULETTE_CONTENT_MODE);
        return Component.translatable("gui.foxmodelloader.roulette.content_mode."
                + mode.name().toLowerCase(Locale.ROOT));
    }

    private List<Tool> tools() {
        return List.of(
                Tool.of(FoxIcon.USERS, Component.translatable("gui.foxmodelloader.roulette.tool.target"),
                        TargetActionSelectionScreen::open),
                Tool.of(FoxIcon.SLIDERS_HORIZONTAL,
                        Component.translatable("gui.foxmodelloader.roulette.settings.title"), this::openSettings),
                Tool.of(FoxIcon.PENCIL, Component.translatable("gui.foxmodelloader.roulette.edit_action"),
                        this::openLayoutEditor));
    }

    private void openSettings() {
        com.micaftic.morpher.util.InputUtil.setScreen(new RouletteSettingsPanel(modelId, renderContext, animatableModel,
                segmentLabel(navigationStack.size() - 1)));
    }

    private void openLayoutEditor() {
        com.micaftic.morpher.util.InputUtil.setScreen(new CustomRouletteEditorScreen(modelId, renderContext));
    }

    @Override
    protected void onPrimary() {
        playClick();
        openLayoutEditor();
    }

    // ---- Rendering ---------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        relayout();
        drawPlate(g, mouseX, mouseY, tools());

        int lmx = logicalMouseX(mouseX);
        int lmy = logicalMouseY(mouseY);
        updateHover(lmx, lmy);

        boolean scaled = layoutScale < 0.999f;
        if (scaled) {
            g.pose().pushMatrix();
            g.pose().translate(centerX, centerY);
            g.pose().scale(layoutScale, layoutScale);
            g.pose().translate(-centerX, -centerY);
        }
        renderSlices(g);
        renderLabels(g);
        renderCenter(g);
        renderPageButtons(g, lmx, lmy);
        if (pageCount() > 1) {
            renderPageIndicator(g);
        }
        if (navigationStack.size() > 1) {
            renderBreadcrumb(g, lmx, lmy);
        }
        if (scaled) {
            g.pose().popMatrix();
        }

        super.extractRenderState(g);
        drawTooltip(g, mouseX, mouseY);
    }

    private void updateHover(int mouseX, int mouseY) {
        float dx = mouseX - centerX;
        float dy = mouseY - centerY;
        float r = (float) Math.sqrt(dx * dx + dy * dy);
        float ang = (float) Math.atan2(dy, dx);
        if (ang < 0.0f) ang += Pie.tau;
        ang = (ang - sliceStartOffset() + Pie.tau) % Pie.tau;
        int idx = Math.clamp((int) (ang / (Pie.tau / 8.0f)), 0, 7);

        hoveredIndex = -1;
        hoveredGearIndex = -1;
        int absoluteIdx = idx + page() * 8;
        if (absoluteIdx < currentProperties.size()
                && r >= RouletteTheme.WHEEL_INNER_R
                && r <= RouletteTheme.WHEEL_OUTER_R) {
            boolean hasGear = currentProperties.getValueAt(absoluteIdx).startsWith("#");
            if (hasGear && r <= RouletteTheme.WHEEL_GEAR_R) hoveredGearIndex = absoluteIdx;
            else hoveredIndex = absoluteIdx;
        }
    }

    private void renderSlices(GuiGraphicsExtractor g) {
        float sliceSpan = Pie.tau / 8.0f;
        for (int i = 0; i < 8; i++) {
            int absoluteIdx = i + page() * 8;
            if (absoluteIdx >= currentProperties.size()) {
                drawSlice(g, i, sliceSpan, RouletteTheme.WHEEL_INNER_R, RouletteTheme.WHEEL_OUTER_R,
                        SLICE_EMPTY, false);
                continue;
            }
            boolean isHover = absoluteIdx == hoveredIndex;
            boolean gearHover = absoluteIdx == hoveredGearIndex;
            boolean isSubmenu = currentProperties.getKeyAt(absoluteIdx).startsWith("#");
            boolean hasGear = currentProperties.getValueAt(absoluteIdx).startsWith("#");

            int mainColor;
            if (isSubmenu) mainColor = isHover ? SLICE_SUBMENU_HOVER : SLICE_SUBMENU;
            else mainColor = isHover ? SLICE_HOVER : SLICE_IDLE;

            if (hasGear) {
                drawSlice(g, i, sliceSpan, RouletteTheme.WHEEL_GEAR_R, RouletteTheme.WHEEL_OUTER_R, mainColor,
                        isHover);
                drawSlice(g, i, sliceSpan, RouletteTheme.WHEEL_INNER_R, RouletteTheme.WHEEL_GEAR_R,
                        gearHover ? SLICE_SUBMENU_HOVER : SLICE_EMPTY, gearHover);
                drawGearIcon(g, i, sliceSpan, gearHover);
            } else {
                drawSlice(g, i, sliceSpan, RouletteTheme.WHEEL_INNER_R, RouletteTheme.WHEEL_OUTER_R, mainColor,
                        isHover);
            }
        }
    }

    private void drawSlice(GuiGraphicsExtractor g, int sliceIndex, float sliceSpan, float inner, float outer, int color,
                           boolean hover) {
        float start = sliceStartOffset() + sliceIndex * sliceSpan + RouletteTheme.GAP_ANGLE_PADDING;
        float end = sliceStartOffset() + (sliceIndex + 1) * sliceSpan - RouletteTheme.GAP_ANGLE_PADDING;
        Pie.draw(g, centerX, centerY, inner, outer, start, end, color, 1.0f);
        Pie.draw(g, centerX, centerY, Math.max(0.0f, outer - 1.0f), outer, start, end,
                hover ? FoxPalette.ACCENT_LINE : SLICE_RIM, 1.0f);
    }

    private void drawGearIcon(GuiGraphicsExtractor g, int sliceIndex, float sliceSpan, boolean hover) {
        float mid = sliceStartOffset() + (sliceIndex + 0.5f) * sliceSpan;
        float r = (RouletteTheme.WHEEL_INNER_R + RouletteTheme.WHEEL_GEAR_R) * 0.5f;
        int size = 12;
        int ix = centerX + Math.round(r * Mth.cos(mid)) - size / 2;
        int iy = centerY + Math.round(r * Mth.sin(mid)) - size / 2;
        FoxDraw.icon(g, FoxIcon.SETTINGS, ix, iy, size, hover ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
    }

    private void renderLabels(GuiGraphicsExtractor g) {
        float sliceSpan = Pie.tau / 8.0f;
        List<KeyMapping> bindings = ExtraAnimationKey.getKeyMappings();
        for (int i = 0; i < 8; i++) {
            int absoluteIdx = i + page() * 8;
            if (absoluteIdx >= currentProperties.size()) continue;
            String text = displayLabel(absoluteIdx);
            if (StringUtils.isBlank(text)) continue;

            float midAngle = sliceStartOffset() + (i + 0.5f) * sliceSpan;
            boolean hasGear = currentProperties.getValueAt(absoluteIdx).startsWith("#");
            boolean isSubmenuLink = currentProperties.getKeyAt(absoluteIdx).startsWith("#");
            boolean hover = absoluteIdx == hoveredIndex || absoluteIdx == hoveredGearIndex;
            float innerEdge = hasGear ? RouletteTheme.WHEEL_GEAR_R : RouletteTheme.WHEEL_INNER_R;
            // Keep the labels on the outer third of the ring, as on board 19.
            float labelR = innerEdge + (RouletteTheme.WHEEL_OUTER_R - innerEdge) * 0.72f;
            int lx = centerX + Math.round(labelR * Mth.cos(midAngle));
            int ly = centerY + Math.round(labelR * Mth.sin(midAngle));

            boolean showKey = page() == 0 && navigationStack.size() == 1 && absoluteIdx < bindings.size();
            int labelWidth = sliceTextWidth(labelR, innerEdge);
            int iconSize = optionIconSize(absoluteIdx, isSubmenuLink, hasGear);
            int totalH = iconSize > 0 ? iconSize + 12 + (showKey ? 10 : 0) : 10 + (showKey ? 10 : 0);
            int y = ly - totalH / 2;
            if (iconSize > 0) {
                drawOptionIcon(g, absoluteIdx, isSubmenuLink, hasGear, lx, y, iconSize, hover);
                y += iconSize + 3;
            }
            drawSliceLabel(g, text, lx, y, labelWidth, isSubmenuLink ? FoxPalette.ACCENT : FoxPalette.TEXT, hover);
            if (showKey) renderKeyBinding(g, absoluteIdx, lx, y + 10, Math.min(labelWidth, 64), bindings, hover);
        }
    }

    private void renderKeyBinding(GuiGraphicsExtractor g, int slot, int x, int y, int maxWidth, List<KeyMapping> bindings,
                                  boolean hover) {
        if (slot >= bindings.size()) return;
        KeyMapping km = bindings.get(slot);
        MutableComponent label = Component.literal("[ ");
        if (km.isUnbound()) label.append(Component.translatable("key.foxmodelloader.extra_animation.none"));
        else label.append(km.getTranslatedKeyMessage());
        label.append(" ]");
        drawSliceLabel(g, label.getString(), x, y, maxWidth, FoxPalette.TEXT_FAINT, hover);
    }

    private int sliceTextWidth(float labelRadius, float innerEdge) {
        float radiusRoom = Math.min(labelRadius - innerEdge - 4.0f, RouletteTheme.WHEEL_OUTER_R - labelRadius - 6.0f);
        float chord = (float) (2.0d * labelRadius
                * Math.sin(Pie.tau / 16.0d - RouletteTheme.GAP_ANGLE_PADDING * 2.0f));
        return Math.clamp((int) Math.min(chord - 18.0f, radiusRoom * 2.0f + 42.0f), 34, 82);
    }

    private int optionIconSize(int absoluteIdx, boolean submenu, boolean hasGear) {
        String key = currentProperties.getKeyAt(absoluteIdx);
        if (submenu || "#return".equals(key) || hasGear) {
            return RouletteTheme.ICON_SIZE_OPTION;
        }
        return 0;
    }

    private void drawOptionIcon(GuiGraphicsExtractor g, int absoluteIdx, boolean submenu, boolean hasGear, int centerX,
                                int y, int size, boolean hover) {
        FoxIcon icon;
        String key = currentProperties.getKeyAt(absoluteIdx);
        if ("#return".equals(key)) {
            icon = FoxIcon.ARROW_LEFT;
        } else if (hasGear) {
            icon = FoxIcon.SETTINGS;
        } else if (submenu) {
            icon = FoxIcon.CHEVRON_RIGHT;
        } else {
            return;
        }
        int pad = hover ? 3 : 2;
        Pie.draw(g, centerX, y + size / 2.0f, 0.0f, size / 2.0f + pad, 0.0f, Pie.tau,
                hover ? 0x33FF6FA8 : 0x14F4F4F4, 1.0f);
        FoxDraw.icon(g, icon, centerX - size / 2, y, size, hover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
    }

    private void drawSliceLabel(GuiGraphicsExtractor g, String text, int centerX, int y, int maxWidth, int color,
                                boolean hover) {
        String clean = text.replace('\n', ' ').trim();
        if (clean.isEmpty() || maxWidth <= 4) {
            return;
        }
        int textWidth = this.font.width(clean);
        int left = centerX - maxWidth / 2;
        if (textWidth <= maxWidth) {
            FoxDraw.text(g, this.font, clean, centerX - textWidth / 2, y, color);
            return;
        }
        if (!hover || layoutScale < 0.999f) {
            // When the wheel is scaled down the scrolling marquee is skipped: the
            // scissor rect is applied in screen space and would not line up with the
            // scaled text. Ellipsis clipping is scale-safe.
            String clipped = FoxDraw.ellipsize(this.font, clean, maxWidth);
            FoxDraw.text(g, this.font, clipped, centerX - this.font.width(clipped) / 2, y, color);
            return;
        }
        int travel = textWidth - maxWidth + 14;
        int offset = (int) ((System.currentTimeMillis() / 55L) % Math.max(1, travel * 2));
        if (offset > travel) {
            offset = travel * 2 - offset;
        }
        g.enableScissor(left, y - 1, left + maxWidth, y + 10);
        try {
            FoxDraw.text(g, this.font, clean, left - offset + 7, y, color);
        } finally {
            g.disableScissor();
        }
    }

    private String displayLabel(int absoluteIdx) {
        String key = currentProperties.getKeyAt(absoluteIdx);
        String value = currentProperties.getValueAt(absoluteIdx);
        String display = value;
        if (value.startsWith("#")) {
            String sub = value.substring(1);
            if (renderGroups.containsKey(sub)) display = renderGroups.get(sub).getName();
        }
        if (StringUtils.isBlank(display)) display = key;
        return ModelMetadataPresenter.getLocalizedModelString(renderContext,
                "properties.extra_animation.%s".formatted(key), display);
    }

    private void renderCenter(GuiGraphicsExtractor g) {
        boolean self = animatableModel.getEntity() == Minecraft.getInstance().player;
        Pie.draw(g, centerX, centerY, 0.0f, RouletteTheme.WHEEL_INNER_R - 1.0f, 0.0f, Pie.tau, CENTER_FILL,
                1.0f);
        Pie.draw(g, centerX, centerY, RouletteTheme.WHEEL_INNER_R - 1.0f, RouletteTheme.WHEEL_INNER_R, 0.0f,
                Pie.tau, FoxPalette.ACCENT_LINE, 1.0f);

        int tint;
        if (self) tint = AnimationLockEvent.isLocked() ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT;
        else tint = FoxPalette.TEXT_SOFT;
        int size = 12;
        FoxDraw.icon(g, self ? FoxIcon.LOCK : FoxIcon.PLAY, centerX - size / 2, centerY - 18, size, tint);
        String group = FoxDraw.ellipsize(this.font, segmentLabel(navigationStack.size() - 1), 36);
        float scale = 1.5f;
        FoxDraw.textScaled(g, this.font, Component.literal(group),
                centerX - this.font.width(group) * scale / 2.0f, centerY, scale, FoxPalette.TEXT);
    }

    private void renderPageButtons(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (pageCount() <= 1) return;
        boolean prevEnabled = page() > 0;
        boolean nextEnabled = (page() + 1) * 8 < currentProperties.size();
        drawPageButton(g, centerX - (int) RouletteTheme.PAGE_BTN_OFFSET, centerY, FoxIcon.CHEVRON_LEFT,
                prevEnabled, mouseX, mouseY);
        drawPageButton(g, centerX + (int) RouletteTheme.PAGE_BTN_OFFSET, centerY, FoxIcon.CHEVRON_RIGHT,
                nextEnabled, mouseX, mouseY);
    }

    private void drawPageButton(GuiGraphicsExtractor g, int x, int y, FoxIcon icon, boolean enabled, int mouseX,
                                int mouseY) {
        int size = 18;
        int bx = x - size / 2;
        int by = y - size / 2;
        boolean hover = enabled && inside(mouseX, mouseY, bx, by, size, size);
        FoxDraw.roundFill(g, bx, by, size, size, 4,
                enabled ? (hover ? PAGE_FILL_HOVER : PAGE_FILL) : PAGE_FILL_DISABLED);
        if (hover) {
            FoxDraw.roundOutline(g, bx, by, size, size, FoxDraw.RADIUS_CONTROL,
                    FoxPalette.ACCENT_LINE);
        }
        FoxDraw.iconCentered(g, icon, bx, by, size, size, 10,
                enabled ? (hover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT) : FoxPalette.TEXT_FAINT);
        if (enabled) {
            hitLogical(bx, by, size, size, null,
                    icon == FoxIcon.CHEVRON_LEFT ? () -> {
                        playClick();
                        previousPage();
                    } : () -> {
                        playClick();
                        nextPage();
                    });
        }
    }

    private void renderPageIndicator(GuiGraphicsExtractor g) {
        String pageStr = String.format("%d/%d", page() + 1, pageCount());
        FoxDraw.textCentered(g, this.font, Component.literal(pageStr), centerX,
                centerY + RouletteTheme.PAGE_INDICATOR_Y_OFFSET, FoxPalette.TEXT_FAINT);
    }

    private void renderBreadcrumb(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = centerY + BREADCRUMB_OFFSET_Y;
        int separatorWidth = this.font.width(" > ");
        int total = 0;
        for (int i = 0; i < navigationStack.size(); i++) {
            total += this.font.width(segmentLabel(i));
            if (i < navigationStack.size() - 1) total += separatorWidth;
        }
        int x = centerX - total / 2;
        for (int i = 0; i < navigationStack.size(); i++) {
            String label = segmentLabel(i);
            int w = this.font.width(label);
            boolean last = i == navigationStack.size() - 1;
            boolean hover = !last && inside(mouseX, mouseY, x, y - 2, w, BREADCRUMB_HIT_H);
            FoxDraw.text(g, this.font, label, x, y,
                    last ? FoxPalette.ACCENT : hover ? FoxPalette.TEXT : FoxPalette.TEXT_FAINT);
            if (hover) {
                FoxDraw.hline(g, x, y + 10, w, FoxPalette.ACCENT_LINE);
                final int index = i;
                hitLogical(x, y - 2, w, BREADCRUMB_HIT_H, null, () -> {
                    playClick();
                    navigateTo(index);
                });
            }
            x += w;
            if (!last) {
                FoxDraw.text(g, this.font, " > ", x, y, FoxPalette.TEXT_FAINT);
                x += separatorWidth;
            }
        }
    }

    // ---- Input -------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean flag) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && clickWheel(logicalMouseX(event.x()), logicalMouseY(event.y()))) {
            return true;
        }
        return super.mouseClicked(event, flag);
    }

    private boolean clickWheel(int mouseX, int mouseY) {
        updateHover(mouseX, mouseY);
        if (hoveredGearIndex >= 0) {
            playClick();
            openGearConfig(hoveredGearIndex);
            return true;
        }
        if (hoveredIndex >= 0) {
            playClick();
            activate(hoveredIndex);
            return true;
        }
        double dx = mouseX - centerX;
        double dy = mouseY - centerY;
        if (dx * dx + dy * dy <= RouletteTheme.WHEEL_INNER_R * RouletteTheme.WHEEL_INNER_R) {
            clickedCenter();
            return true;
        }
        return false;
    }

    private void activate(int index) {
        String key = currentProperties.getKeyAt(index);
        if ("#return".equals(key)) navigateBack();
        else if (key.startsWith("#")) navigateToSubmenu(key);
        else playAnimation(key, index);
    }

    private void openGearConfig(int index) {
        String value = currentProperties.getValueAt(index);
        if (!value.startsWith("#")) return;
        String sub = value.substring(1);
        if (hasConfigGroup(sub)) {
            com.micaftic.morpher.util.InputUtil.setScreen(new ModelSettingsScreen(renderContext, animatableModel, this, sub,
                    false));
        }
    }

    private void clickedCenter() {
        if (animatableModel.getEntity() == Minecraft.getInstance().player) {
            AnimationLockEvent.toggleLock();
        } else {
            NetworkHandler.sendToServer(C2SPlayAnimationPacket.createWithIndex(animatableModel.getEntity().getId()));
            onClose();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY < 0.0) nextPage();
        else previousPage();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (KeyMappingFactory.isActiveAndMatches(AnimationRouletteKey.KEY_ROULETTE, event.key(), event.keycode())) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    // ---- Navigation --------------------------------------------------------

    private void previousPage() {
        currentNavEntry.setValue(Math.max(0, page() - 1));
    }

    private void nextPage() {
        if ((page() + 1) * 8 < currentProperties.size()) currentNavEntry.setValue(page() + 1);
    }

    private void navigateTo(int targetIndex) {
        while (navigationStack.size() > targetIndex + 1) navigationStack.removeLast();
        com.micaftic.morpher.util.InputUtil.setScreen(new UnifiedRouletteScreen(lastModelId, renderContext, animatableModel));
    }

    private void navigateToSubmenu(String value) {
        if (navigationStack.size() > 5) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null) {
                p.sendSystemMessage(Component.translatable("gui.foxmodelloader.roulette.too_long"));
            }
            return;
        }
        String sub = value.substring(1);
        if (textProperties.get(sub) != null) {
            navigationStack.addLast(MutablePair.of(sub, 0));
            com.micaftic.morpher.util.InputUtil.setScreen(new UnifiedRouletteScreen(lastModelId, renderContext, animatableModel));
        }
    }

    private void navigateBack() {
        if (navigationStack.size() > 1) {
            navigationStack.removeLast();
            com.micaftic.morpher.util.InputUtil.setScreen(new UnifiedRouletteScreen(lastModelId, renderContext, animatableModel));
            return;
        }
        com.micaftic.morpher.util.InputUtil.setScreen(null);
    }

    private void playAnimation(String key, int index) {
        LocalPlayer player = Minecraft.getInstance().player;
        Entity entity = animatableModel.getEntity();
        boolean online = NetworkHandler.isClientConnected();
        AnimationRouletteDebugLog.info("client select key={} online={} custom={} index={} model={} entityId={}",
                key, online, usingCustomLayout, index, lastModelId, entity == null ? -1 : entity.getId());
        if (online && entity != null) {
            if (usingCustomLayout) {
                int realIndex = customOriginalIndexMap.getOrDefault(key, index);
                String realCategory = customOriginalCategoryMap.getOrDefault(key, StringPool.EMPTY);
                AnimationRouletteDebugLog.info("client send custom key={} index={} category={} entityId={}",
                        key, realIndex, realCategory, entity.getId());
                if (entity == player) NetworkHandler.sendToServer(new C2SPlayAnimationPacket(realIndex, realCategory, key));
                else NetworkHandler.sendToServer(new C2SPlayAnimationPacket(realIndex, realCategory, entity.getId(), key));
            } else {
                Pair<String, Integer> last = navigationStack.peekLast();
                String submenu = (last != null && StringUtils.isNotBlank(last.getLeft())) ? last.getLeft()
                        : StringPool.EMPTY;
                AnimationRouletteDebugLog.info("client send original key={} index={} category={} entityId={}",
                        key, index, submenu, entity.getId());
                if (entity == player) NetworkHandler.sendToServer(new C2SPlayAnimationPacket(index, submenu, key));
                else NetworkHandler.sendToServer(new C2SPlayAnimationPacket(index, submenu, entity.getId(), key));
            }
        } else if (player != null) {
            PlayerCapability.get(player).ifPresent(cap -> cap.requestModelSwitch(key));
            AnimationRouletteDebugLog.info("client local fallback key={} model={}", key, lastModelId);
        }
        if (player != null && GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG.get()) {
            player.sendSystemMessage(Component.translatable("message.foxmodelloader.model.animation_roulette.play", key));
        }
        com.micaftic.morpher.util.InputUtil.setScreen(null);
    }

    private void playClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f, 1.0f));
    }

    private boolean hasConfigGroup(String id) {
        ExtraAnimationButtons group = renderGroups.get(id);
        return group != null && group.getConfigForms() != null && group.getConfigForms().length > 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Board 21: roulette settings --------------------------------------

    private static boolean boolValue(Supplier<Boolean> value) {
        try {
            return Boolean.TRUE.equals(value.get());
        } catch (Exception exception) {
            return false;
        }
    }

    private static double doubleValue(Supplier<Double> value) {
        try {
            Double v = value.get();
            return v != null ? v : 0.0d;
        } catch (Exception exception) {
            return 0.0d;
        }
    }

    private static GeneralConfig.RouletteContentMode enumValue(
            Supplier<GeneralConfig.RouletteContentMode> value) {
        try {
            GeneralConfig.RouletteContentMode v = value.get();
            return v != null ? v : GeneralConfig.RouletteContentMode.ORIGINAL;
        } catch (Exception exception) {
            return GeneralConfig.RouletteContentMode.ORIGINAL;
        }
    }

    /**
     * Settings plate for the roulette (board 21). Every row is wired to the
     * config key the mod already owns: the content mode, the play hint toggle,
     * the global sound volume, the custom layout editor and the current model's
     * own config forms.
     */
    public static final class RouletteSettingsPanel extends FoxPanelScreen {
        private static final int PILL_W = 150;
        private static final int PILL_H = 22;
        private static final int DESC_OFFSET_Y = 12;
        private static final int[] ROW_TOP = {10, 59, 96, 145, 182};
        private static final int NOTE_TOP = 231;

        private final String modelId;
        private final ModelAssembly modelAssembly;
        private final AnimatableEntity<?> animatable;
        private final String groupName;

        public RouletteSettingsPanel(String modelId, ModelAssembly modelAssembly, AnimatableEntity<?> animatable,
                                     String groupName) {
            super(Component.translatable("gui.foxmodelloader.roulette.settings.title"));
            this.modelId = modelId;
            this.modelAssembly = modelAssembly;
            this.animatable = animatable;
            this.groupName = groupName;
        }

        @Override
        protected void init() {
            relayout();
            this.subtitle = Component.translatable("gui.foxmodelloader.roulette.settings.subtitle", modelId,
                    groupName);
            this.primaryLabel = Component.translatable("gui.foxmodelloader.roulette.settings.done");
        }

        private List<Tool> tools() {
            return List.of(
                    Tool.of(FoxIcon.ARROW_LEFT, Component.translatable("gui.back"), this::backToRoulette),
                    Tool.of(FoxIcon.PENCIL, Component.translatable("gui.foxmodelloader.roulette.edit_action"),
                            this::openLayoutEditor),
                    Tool.of(FoxIcon.BOX,
                            Component.translatable("gui.foxmodelloader.model_panel.setting.model_settings"),
                            this::openModelSettings));
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g) {
            int mouseX = g.mouseX();
            int mouseY = g.mouseY();
            float partialTick = g.partialTicks();
            relayout();
            drawPlate(g, mouseX, mouseY, tools());
            renderRows(g, mouseX, mouseY);
            super.extractRenderState(g);
            drawTooltip(g, mouseX, mouseY);
        }

        private void renderRows(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            contentModeRow(g, bodyTop() + ROW_TOP[0], mouseX, mouseY);
            hintRow(g, bodyTop() + ROW_TOP[1], mouseX, mouseY);
            volumeRow(g, bodyTop() + ROW_TOP[2], mouseX, mouseY);
            actionRow(g, bodyTop() + ROW_TOP[3],
                    Component.translatable("gui.foxmodelloader.roulette.editor.custom_layout"), null,
                    Component.translatable("gui.foxmodelloader.model_panel.setting.edit"),
                    this::openLayoutEditor, mouseX, mouseY);
            actionRow(g, bodyTop() + ROW_TOP[4],
                    Component.translatable("gui.foxmodelloader.model_panel.setting.model_settings"),
                    Component.translatable("gui.foxmodelloader.model_panel.setting.model_settings.desc"),
                    Component.translatable("gui.foxmodelloader.model_panel.setting.open"),
                    this::openModelSettings, mouseX, mouseY);
            FoxDraw.text(g, this.font,
                    Component.translatable("gui.foxmodelloader.roulette.settings.note"), bodyLeft(),
                    bodyTop() + NOTE_TOP, FoxPalette.TEXT_FAINT);
        }

        private void labelBlock(GuiGraphicsExtractor g, int y, Component label, Component description) {
            FoxDraw.text(g, this.font, label, bodyLeft(), y, FoxPalette.TEXT);
            if (description != null) {
                FoxDraw.text(g, this.font, description, bodyLeft(), y + DESC_OFFSET_Y, FoxPalette.TEXT_SOFT);
            }
        }

        private void contentModeRow(GuiGraphicsExtractor g, int y, int mouseX, int mouseY) {
            labelBlock(g, y, Component.translatable("gui.foxmodelloader.roulette.settings.content_mode"),
                    Component.translatable("gui.foxmodelloader.roulette.settings.content_mode.desc"));
            int pillX = bodyRight() - PILL_W;
            int pillY = y - 7;
            boolean hover = inside(mouseX, mouseY, pillX, pillY, PILL_W, PILL_H);
            FoxDraw.dropdown(g, this.font, contentModeLabel(), pillX, pillY, PILL_W, PILL_H, hover, false);
            hit(pillX, pillY, PILL_W, PILL_H, null, this::cycleContentMode);
        }

        private void hintRow(GuiGraphicsExtractor g, int y, int mouseX, int mouseY) {
            boolean on = boolValue(GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG);
            labelBlock(g, y, Component.translatable("gui.foxmodelloader.model_panel.setting.sound_roulette_message"),
                    Component.translatable("gui.foxmodelloader.model_panel.setting.sound_roulette_message.desc"));
            int toggleX = bodyRight() - 24;
            boolean hover = inside(mouseX, mouseY, toggleX, y + 2, 24, 12);
            FoxDraw.toggle(g, toggleX, y + 2, on, hover);
            hit(toggleX - 6, y - 4, 36, 22, null, () -> {
                GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG.set(!on);
                GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG.save();
            });
        }

        private void volumeRow(GuiGraphicsExtractor g, int y, int mouseX, int mouseY) {
            labelBlock(g, y, Component.translatable("gui.foxmodelloader.model_panel.setting.sound_volume"),
                    Component.translatable("gui.foxmodelloader.model_panel.setting.sound_volume.desc"));
            int percent = (int) Math.round(doubleValue(GeneralConfig.SOUND_VOLUME));
            int sliderX = bodyRight() - PILL_W;
            int sliderW = PILL_W - 34;
            boolean hover = inside(mouseX, mouseY, sliderX, y - 3, sliderW, 16);
            FoxDraw.slider(g, sliderX, y, sliderW, percent / 100.0f, hover);
            FoxDraw.textRight(g, this.font, Component.literal(percent + "%"), bodyRight(), y,
                    FoxPalette.TEXT_SOFT);
            hit(sliderX, y - 3, sliderW, 16, null, () -> applyVolume(sliderX, sliderW, mouseX));
        }

        private void applyVolume(int sliderX, int sliderW, int mouseX) {
            int percent = Math.clamp(Math.round((mouseX - sliderX) / (float) Math.max(1, sliderW) * 100.0f), 0, 100);
            GeneralConfig.SOUND_VOLUME.set((double) percent);
            GeneralConfig.SOUND_VOLUME.save();
        }

        private void actionRow(GuiGraphicsExtractor g, int y, Component label, Component description, Component action,
                               Runnable onClick, int mouseX, int mouseY) {
            labelBlock(g, y, label, description);
            boolean hover = inside(mouseX, mouseY, bodyLeft(), y - 6, bodyRight() - bodyLeft(), 30);
            // 动作文案自带 "›"（语言文件里是「编辑 ›」「打开 ›」），行尾再画一个就成了双箭头；
            // 而且图标原来只离右边 8px，和文案的箭头叠在一起。统一去尾箭头 + 往里收。
            String actionLabel = action.getString().replaceAll("\\s*[›>»]+\\s*$", "");
            int textW = this.font.width(actionLabel);
            FoxDraw.text(g, this.font, Component.literal(actionLabel), bodyRight() - textW - 16, y,
                    hover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
            FoxDraw.icon(g, FoxIcon.CHEVRON_RIGHT, bodyRight() - 12, y, 8,
                    hover ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
            hit(bodyLeft(), y - 6, bodyRight() - bodyLeft(), 30, null, onClick);
        }

        private Component contentModeLabel() {
            return UnifiedRouletteScreen.contentModeLabel();
        }

        private void cycleContentMode() {
            GeneralConfig.RouletteContentMode next =
                    enumValue(GeneralConfig.ROULETTE_CONTENT_MODE) == GeneralConfig.RouletteContentMode.CUSTOM
                            ? GeneralConfig.RouletteContentMode.ORIGINAL
                            : GeneralConfig.RouletteContentMode.CUSTOM;
            GeneralConfig.ROULETTE_CONTENT_MODE.set(next);
            GeneralConfig.ROULETTE_CONTENT_MODE.save();
            invalidateLayoutCache();
        }

        private void backToRoulette() {
            com.micaftic.morpher.util.InputUtil.setScreen(new UnifiedRouletteScreen(modelId, modelAssembly, animatable));
        }

        private void openLayoutEditor() {
            com.micaftic.morpher.util.InputUtil.setScreen(new CustomRouletteEditorScreen(modelId, modelAssembly));
        }

        private void openModelSettings() {
            com.micaftic.morpher.util.InputUtil.setScreen(new ModelSettingsScreen(modelAssembly, animatable, this, null, false));
        }

        @Override
        protected void onPrimary() {
            backToRoulette();
        }
    }
}
