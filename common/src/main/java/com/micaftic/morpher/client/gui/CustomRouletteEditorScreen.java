package com.micaftic.morpher.client.gui;

import com.micaftic.morpher.capability.PlayerCapability;
import com.micaftic.morpher.client.animation.custom.CustomRouletteEntry;
import com.micaftic.morpher.client.animation.custom.CustomRouletteGroup;
import com.micaftic.morpher.client.animation.custom.CustomRouletteLayout;
import com.micaftic.morpher.client.animation.custom.CustomRouletteStore;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.client.model.ModelAssembly;
import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.core.gui.UnifiedRouletteScreen;
import com.micaftic.morpher.resource.models.ModelProperties;
import com.micaftic.morpher.util.data.OrderedStringMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Custom roulette layout editor (board 20 of the UI design).
 *
 * <p>Two 431px columns on a {@link FoxPanelScreen} plate: the left column lists
 * every animation the model ships with (with a live search field), the right
 * column owns the pending layout - the root group plus the user's groups and
 * their animations. Clicking a left row adds it to the selected group, clicking
 * a right entry removes it, and the toolbar saves or reverts the layout through
 * {@link CustomRouletteStore}. Behaviour is unchanged from the previous editor;
 * only the chrome moved to the design kit.</p>
 */
public class CustomRouletteEditorScreen extends FoxPanelScreen {
    private static final int ROW_H = 31;
    private static final int COLUMN_GAP = 18;
    private static final int FIELD_H = 22;

    private final String modelId;
    private final ModelAssembly modelAssembly;
    private final List<CustomRouletteEntry> availableAnimations;
    private final List<CustomRouletteEntry> filteredAnimations = new ArrayList<>();
    private final List<CustomRouletteEntry> pendingRootEntries;
    private final List<MutableGroup> pendingGroups;

    private int selectedGroupIndex = -1;
    private int leftScroll;
    private int rightScroll;
    private String query = "";

    private int columnW;
    private int leftX;
    private int rightX;
    private int headingY;
    private int fieldY;
    private int headerY;
    private int listTop;
    private int listBottom;

    private EditBox search;

    private static class MutableGroup {
        String name;
        final List<CustomRouletteEntry> animations = new ArrayList<>();

        MutableGroup(String name) {
            this.name = name;
        }
    }

    public CustomRouletteEditorScreen(String modelId, ModelAssembly modelAssembly) {
        super(Component.translatable("gui.foxmodelloader.roulette.editor.title"));
        this.modelId = modelId == null ? "" : modelId;
        this.modelAssembly = modelAssembly;
        this.availableAnimations = buildAvailableAnimations();

        CustomRouletteLayout existing = CustomRouletteStore.load(this.modelId);
        if (existing != null) {
            this.pendingRootEntries = new ArrayList<>(existing.rootEntries());
            this.pendingGroups = new ArrayList<>();
            for (CustomRouletteGroup group : existing.groups()) {
                MutableGroup mutable = new MutableGroup(group.name());
                mutable.animations.addAll(group.animations());
                this.pendingGroups.add(mutable);
            }
        } else {
            this.pendingRootEntries = new ArrayList<>();
            this.pendingGroups = new ArrayList<>();
        }
    }

    private List<CustomRouletteEntry> buildAvailableAnimations() {
        List<CustomRouletteEntry> list = new ArrayList<>();
        ModelProperties props = modelAssembly.getModelData().getModelProperties();
        OrderedStringMap<String, String> rootAnims = props.getExtraAnimation();
        for (int i = 0; i < rootAnims.size(); i++) {
            String key = rootAnims.getKeyAt(i);
            if (!key.startsWith("#")) list.add(new CustomRouletteEntry(key, "", i, rootAnims.getValueAt(i)));
        }
        Map<String, OrderedStringMap<String, String>> classify = props.getExtraAnimationClassify();
        for (Map.Entry<String, OrderedStringMap<String, String>> entry : classify.entrySet()) {
            String category = entry.getKey();
            OrderedStringMap<String, String> subAnims = entry.getValue();
            for (int i = 0; i < subAnims.size(); i++) {
                String key = subAnims.getKeyAt(i);
                if (!key.startsWith("#")) list.add(new CustomRouletteEntry(key, category, i, subAnims.getValueAt(i)));
            }
        }
        return list;
    }

    @Override
    protected void init() {
        relayout();
        clearWidgets();
        this.columnW = Math.max(120, (bodyRight() - bodyLeft() - COLUMN_GAP) / 2);
        this.leftX = bodyLeft();
        this.rightX = bodyLeft() + columnW + COLUMN_GAP;
        this.headingY = panelY + (compact ? 64 : 102);
        this.fieldY = panelY + (compact ? 82 : 124);
        this.headerY = panelY + (compact ? 108 : 165);
        this.listTop = panelY + (compact ? 124 : 184);
        this.listBottom = panelY + panelH - (compact ? 12 : 20);

        this.subtitle = Component.translatable("gui.foxmodelloader.roulette.editor.subtitle", modelId);

        this.search = new EditBox(this.font, leftX + 24, fieldY + 7, columnW - 32, 10,
                Component.translatable("gui.foxmodelloader.roulette.editor.search"));
        this.search.setBordered(false);
        this.search.setMaxLength(48);
        this.search.setTextColor(FoxPalette.TEXT);
        this.search.setHint(Component.translatable("gui.foxmodelloader.roulette.editor.search"));
        this.search.setResponder(text -> {
            this.query = text;
            applyFilter();
        });
        this.search.setValue(query);
        applyFilter();
        addRenderableWidget(this.search);
    }

    private List<Tool> tools() {
        return List.of(
                Tool.of(FoxIcon.ARROW_LEFT, Component.translatable("gui.back"), this::backToRoulette),
                Tool.of(FoxIcon.PLUS, Component.translatable("gui.foxmodelloader.roulette.editor.new_group"),
                        this::createNewGroup),
                Tool.of(FoxIcon.TRASH, Component.translatable("gui.foxmodelloader.roulette.editor.delete_group"),
                        this::deleteSelectedGroup),
                Tool.of(FoxIcon.REFRESH_CW, Component.translatable("gui.foxmodelloader.roulette.editor.revert"),
                        this::revertLayout),
                Tool.gap(FoxIcon.SAVE, Component.translatable("gui.foxmodelloader.roulette.editor.save"),
                        this::saveLayout),
                Tool.of(FoxIcon.SLIDERS_HORIZONTAL,
                        Component.translatable("gui.foxmodelloader.roulette.settings.title"), this::openSettings));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        relayout();
        drawPlate(g, mouseX, mouseY, tools());
        renderColumns(g, mouseX, mouseY);
        renderLeftList(g, mouseX, mouseY);
        renderRightList(g, mouseX, mouseY);
        super.extractRenderState(g);
        drawTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void onPrimary() {
        // Board 20 has no primary action: saving lives on the toolbar.
    }

    @Override
    protected boolean isPrimaryVisible() {
        return false;
    }

    // ---- Columns -----------------------------------------------------------

    private void renderColumns(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        renderColumnHead(g, leftX, Component.translatable("gui.foxmodelloader.roulette.editor.available"),
                Component.translatable("gui.foxmodelloader.roulette.editor.column_animation"));
        renderColumnHead(g, rightX, Component.translatable("gui.foxmodelloader.roulette.editor.custom_layout"),
                Component.translatable("gui.foxmodelloader.roulette.editor.column_group_animation"));

        FoxDraw.surface(g, leftX, fieldY, columnW, FIELD_H, FoxDraw.RADIUS_CONTROL,
                FoxPalette.SURFACE_2, FoxPalette.OUTLINE);
        FoxDraw.icon(g, FoxIcon.SEARCH, leftX + 8, fieldY + 6, 10, FoxPalette.TEXT_FAINT);

        boolean hover = inside(mouseX, mouseY, rightX, fieldY, columnW, FIELD_H);
        FoxDraw.dropdown(g, this.font,
                Component.translatable("gui.foxmodelloader.roulette.editor.group", targetGroupName()), rightX,
                fieldY, columnW, FIELD_H, hover, false);
        hit(rightX, fieldY, columnW, FIELD_H, null, this::cycleTargetGroup);
    }

    private void renderColumnHead(GuiGraphicsExtractor g, int x, Component heading, Component column) {
        FoxDraw.textScaled(g, this.font, heading, x, headingY, 1.25f, FoxPalette.TEXT);
        FoxDraw.text(g, this.font, column, x, headerY, FoxPalette.TEXT_FAINT);
        FoxDraw.hline(g, x, headerY + 13, columnW, FoxPalette.DIVIDER);
    }

    // ---- Lists -------------------------------------------------------------

    private void renderLeftList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int viewH = listBottom - listTop;
        int contentH = filteredAnimations.size() * ROW_H;
        leftScroll = Math.clamp(leftScroll, 0, Math.max(0, contentH - viewH));
        Set<String> added = addedKeys();
        beginScroll(g, leftX, listTop, columnW, viewH);
        for (int i = 0; i < filteredAnimations.size(); i++) {
            int rowY = listTop + i * ROW_H - leftScroll;
            if (rowY + ROW_H <= listTop || rowY >= listBottom) continue;
            CustomRouletteEntry entry = filteredAnimations.get(i);
            boolean alreadyAdded = added.contains(keyOf(entry));
            boolean hover = !alreadyAdded && inside(mouseX, mouseY, leftX, rowY, columnW, ROW_H);
            drawRow(g, leftX, rowY, hover, false);
            FoxDraw.text(g, this.font,
                    Component.literal(FoxDraw.ellipsize(this.font, listLabel(entry), columnW - 26)), leftX + 10,
                    rowY + 11, alreadyAdded ? FoxPalette.TEXT_FAINT : FoxPalette.TEXT);
            if (!alreadyAdded) {
                final int index = i;
                hit(leftX, rowY, columnW, ROW_H, null, () -> addAnimation(index));
            }
        }
        endScroll(g);
        drawScrollbar(g, leftX + columnW - 4, listTop, viewH, leftScroll, contentH);
    }

    private void renderRightList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int viewH = listBottom - listTop;
        int contentH = rightContentHeight();
        rightScroll = Math.clamp(rightScroll, 0, Math.max(0, contentH - viewH));
        beginScroll(g, rightX, listTop, columnW, viewH);
        int logical = renderRootRows(g, mouseX, mouseY, 0);
        for (int groupIndex = 0; groupIndex < pendingGroups.size(); groupIndex++) {
            logical = renderGroupRows(g, mouseX, mouseY, logical, groupIndex);
        }
        endScroll(g);
        drawScrollbar(g, rightX + columnW - 4, listTop, viewH, rightScroll, contentH);
    }

    private int renderRootRows(GuiGraphicsExtractor g, int mouseX, int mouseY, int logical) {
        int rowY = rowTop(logical);
        if (rowVisible(rowY)) {
            boolean selected = selectedGroupIndex < 0;
            boolean hover = inside(mouseX, mouseY, rightX, rowY, columnW, ROW_H);
            drawRow(g, rightX, rowY, hover, selected);
            FoxDraw.text(g, this.font, Component.translatable("gui.foxmodelloader.roulette.path.root"),
                    rightX + 10, rowY + 11, selected ? FoxPalette.ACCENT : FoxPalette.TEXT);
            hit(rightX, rowY, columnW, ROW_H, null, () -> selectedGroupIndex = -1);
        }
        logical++;
        for (int i = 0; i < pendingRootEntries.size(); i++) {
            int entryY = rowTop(logical);
            if (rowVisible(entryY)) {
                boolean hover = inside(mouseX, mouseY, rightX, entryY, columnW, ROW_H);
                drawRow(g, rightX, entryY, hover, false);
                FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                                listLabel(pendingRootEntries.get(i)), columnW - 40)), rightX + 22, entryY + 11,
                        FoxPalette.TEXT_SOFT);
                FoxDraw.icon(g, FoxIcon.X, rightX + columnW - 18, entryY + 11, 8,
                        hover ? FoxPalette.DANGER : FoxPalette.TEXT_FAINT);
                final int index = i;
                hit(rightX, entryY, columnW, ROW_H, null, () -> pendingRootEntries.remove(index));
            }
            logical++;
        }
        return logical;
    }

    private int renderGroupRows(GuiGraphicsExtractor g, int mouseX, int mouseY, int logical, int groupIndex) {
        MutableGroup group = pendingGroups.get(groupIndex);
        int rowY = rowTop(logical);
        if (rowVisible(rowY)) {
            boolean selected = groupIndex == selectedGroupIndex;
            boolean hover = inside(mouseX, mouseY, rightX, rowY, columnW, ROW_H);
            drawRow(g, rightX, rowY, hover, selected);
            FoxDraw.text(g, this.font, Component.literal("#" + group.name), rightX + 10, rowY + 11,
                    selected ? FoxPalette.ACCENT : FoxPalette.TEXT);
            hit(rightX, rowY, columnW, ROW_H, null, () -> selectedGroupIndex = groupIndex);
        }
        logical++;
        for (int i = 0; i < group.animations.size(); i++) {
            int entryY = rowTop(logical);
            if (rowVisible(entryY)) {
                boolean hover = inside(mouseX, mouseY, rightX, entryY, columnW, ROW_H);
                drawRow(g, rightX, entryY, hover, false);
                FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                                listLabel(group.animations.get(i)), columnW - 40)), rightX + 22, entryY + 11,
                        FoxPalette.TEXT_SOFT);
                FoxDraw.icon(g, FoxIcon.X, rightX + columnW - 18, entryY + 11, 8,
                        hover ? FoxPalette.DANGER : FoxPalette.TEXT_FAINT);
                final int index = i;
                hit(rightX, entryY, columnW, ROW_H, null, () -> group.animations.remove(index));
            }
            logical++;
        }
        return logical;
    }

    private int rowTop(int logical) {
        return listTop + logical * ROW_H - rightScroll;
    }

    private boolean rowVisible(int rowY) {
        return rowY + ROW_H > listTop && rowY < listBottom;
    }

    private void drawRow(GuiGraphicsExtractor g, int x, int y, boolean hover, boolean selected) {
        if (selected) {
            FoxDraw.roundFill(g, x, y, columnW, ROW_H, FoxDraw.RADIUS_CARD,
                    FoxPalette.ACCENT_WASH);
            FoxDraw.roundFill(g, x, y + 2, 2, ROW_H - 4, 1, FoxPalette.ACCENT);
        } else if (hover) {
            FoxDraw.roundFill(g, x, y, columnW, ROW_H, FoxDraw.RADIUS_CARD,
                    FoxPalette.SURFACE_3);
        }
        FoxDraw.hline(g, x, y + ROW_H - 1, columnW, FoxPalette.DIVIDER);
    }

    private void drawScrollbar(GuiGraphicsExtractor g, int x, int y, int viewH, int scroll, int contentH) {
        if (contentH <= viewH || viewH <= 0) return;
        float ratio = (float) viewH / contentH;
        float thumb = (float) scroll / Math.max(1, contentH - viewH);
        FoxDraw.scrollbar(g, x, y, viewH, thumb, ratio, false);
    }

    // ---- Data helpers ------------------------------------------------------

    private void applyFilter() {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredAnimations.clear();
        for (CustomRouletteEntry entry : availableAnimations) {
            if (needle.isEmpty() || listLabel(entry).toLowerCase(Locale.ROOT).contains(needle)) {
                filteredAnimations.add(entry);
            }
        }
        leftScroll = 0;
    }

    private Set<String> addedKeys() {
        Set<String> added = new HashSet<>();
        for (CustomRouletteEntry entry : pendingRootEntries) added.add(keyOf(entry));
        for (MutableGroup group : pendingGroups) for (CustomRouletteEntry entry : group.animations) added.add(keyOf(entry));
        return added;
    }

    private String keyOf(CustomRouletteEntry entry) {
        return entry.key() + "@" + entry.category();
    }

    private String listLabel(CustomRouletteEntry entry) {
        String label = localizedLabel(entry);
        return StringUtils.isNotBlank(entry.category()) ? "[" + entry.category() + "] " + label : label;
    }

    private String localizedLabel(CustomRouletteEntry entry) {
        String path = StringUtils.isBlank(entry.category())
                ? "properties.extra_animation.%s".formatted(entry.key())
                : "properties.extra_animation_classify.%s.%s".formatted(entry.category(), entry.key());
        return ModelMetadataPresenter.getLocalizedModelString(modelAssembly, path, entry.displayLabel());
    }

    private int rightContentHeight() {
        int rows = 1 + pendingRootEntries.size();
        for (MutableGroup group : pendingGroups) rows += 1 + group.animations.size();
        return rows * ROW_H;
    }

    private String targetGroupName() {
        if (selectedGroupIndex >= 0 && selectedGroupIndex < pendingGroups.size()) {
            return pendingGroups.get(selectedGroupIndex).name;
        }
        return Component.translatable("gui.foxmodelloader.roulette.path.root").getString();
    }

    private void cycleTargetGroup() {
        selectedGroupIndex = selectedGroupIndex + 1 < pendingGroups.size() ? selectedGroupIndex + 1 : -1;
    }

    private void addAnimation(int index) {
        if (index < 0 || index >= filteredAnimations.size()) return;
        CustomRouletteEntry entry = filteredAnimations.get(index);
        if (addedKeys().contains(keyOf(entry))) return;
        if (selectedGroupIndex < 0) pendingRootEntries.add(entry);
        else if (selectedGroupIndex < pendingGroups.size()) pendingGroups.get(selectedGroupIndex).animations.add(entry);
    }

    // ---- Actions -----------------------------------------------------------

    private void saveLayout() {
        List<CustomRouletteGroup> groups = new ArrayList<>();
        for (MutableGroup group : pendingGroups) {
            groups.add(new CustomRouletteGroup(group.name, new ArrayList<>(group.animations)));
        }
        CustomRouletteStore.save(new CustomRouletteLayout(modelId, new ArrayList<>(pendingRootEntries), groups));
        try {
            GeneralConfig.ROULETTE_CONTENT_MODE.set(GeneralConfig.RouletteContentMode.CUSTOM);
        } catch (Exception ignored) {
        }
        UnifiedRouletteScreen.invalidateLayoutCache();
        LocalPlayer player = minecraft != null ? minecraft.player : null;
        if (player != null) {
            player.sendSystemMessage(Component.translatable("message.foxmodelloader.roulette.editor.saved"));
        }
        onClose();
    }

    private void revertLayout() {
        CustomRouletteStore.delete(modelId);
        pendingRootEntries.clear();
        pendingGroups.clear();
        selectedGroupIndex = -1;
        try {
            GeneralConfig.ROULETTE_CONTENT_MODE.set(GeneralConfig.RouletteContentMode.ORIGINAL);
        } catch (Exception ignored) {
        }
        UnifiedRouletteScreen.invalidateLayoutCache();
        LocalPlayer player = minecraft != null ? minecraft.player : null;
        if (player != null) {
            player.sendSystemMessage(Component.translatable("message.foxmodelloader.roulette.editor.reverted"));
        }
        onClose();
    }

    private void createNewGroup() {
        pendingGroups.add(new MutableGroup("Group" + (pendingGroups.size() + 1)));
        selectedGroupIndex = pendingGroups.size() - 1;
        rightScroll = 0;
    }

    private void deleteSelectedGroup() {
        if (selectedGroupIndex >= 0 && selectedGroupIndex < pendingGroups.size()) {
            pendingGroups.remove(selectedGroupIndex);
            selectedGroupIndex = pendingGroups.isEmpty() ? -1 : Math.min(selectedGroupIndex, pendingGroups.size() - 1);
        }
    }

    private void backToRoulette() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null) {
            java.util.Optional<PlayerCapability> capability = PlayerCapability.get(player);
            if (capability.isPresent()) {
                com.micaftic.morpher.util.InputUtil.setScreen(new UnifiedRouletteScreen(modelId, modelAssembly, capability.get()));
                return;
            }
        }
        onClose();
    }

    private void openSettings() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        PlayerCapability.get(player).ifPresent(capability -> com.micaftic.morpher.util.InputUtil.setScreen(
                new UnifiedRouletteScreen.RouletteSettingsPanel(modelId, modelAssembly, capability,
                        targetGroupName())));
    }

    // ---- Input -------------------------------------------------------------

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int viewH = listBottom - listTop;
        if (inside(mouseX, mouseY, leftX, listTop, columnW, viewH)) {
            leftScroll = Math.clamp(leftScroll - (int) (scrollY * ROW_H), 0,
                    Math.max(0, filteredAnimations.size() * ROW_H - viewH));
            return true;
        }
        if (inside(mouseX, mouseY, rightX, listTop, columnW, viewH)) {
            rightScroll = Math.clamp(rightScroll - (int) (scrollY * ROW_H), 0,
                    Math.max(0, rightContentHeight() - viewH));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
