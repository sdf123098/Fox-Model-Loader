package com.micaftic.morpher.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.micaftic.morpher.capability.PlayerCapability;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxPanelScreen;
import com.micaftic.morpher.core.compat.touhoulittlemaid.MaidCapability;
import com.micaftic.morpher.core.compat.touhoulittlemaid.TouhouLittleMaidCompat;
import com.micaftic.morpher.core.compat.touhoulittlemaid.TouhouMaidCompat;
import com.micaftic.morpher.core.gui.UnifiedRouletteScreen;
import com.micaftic.morpher.fakeplayer.FakePlayerListCache;
import com.micaftic.morpher.fakeplayer.FakePlayerListEntry;
import com.micaftic.morpher.network.NetworkHandler;
import com.micaftic.morpher.network.message.C2SRequestFakePlayerListPacket;
import com.micaftic.morpher.util.InputUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 统一的目标动作轮盘选人屏（设计板 23）。
 *
 * <p>本屏不读取 {@code Minecraft.hitResult}，而是用服务端下发的假人快照加附近已加载的
 * 女仆实体构表，再把选中的实体交给既有的统一动作轮盘。表体可搜索、可滚动：单击选中一行，
 * 再按主按钮（或在已选中的行上再点一次）打开轮盘。</p>
 */
public final class TargetActionSelectionScreen extends FoxPanelScreen {
    private static final int ROW_H = 46;
    private static final int HEADER_H = 23;
    private static final int SEARCH_H = 22;

    private final List<TargetRow> targets = new ArrayList<>();
    private final List<TargetRow> visible = new ArrayList<>();
    private int page;
    private int selected = -1;
    private int refreshTicks;
    private int lastFingerprint = Integer.MIN_VALUE;
    private String searchText = "";
    private EditBox searchBox;

    private int tableX;
    private int tableY;
    private int tableW;
    private int headerY;
    private int visibleRows;
    private int searchX;
    private int searchY;
    private int searchW;

    private TargetActionSelectionScreen() {
        super(Component.translatable("gui.foxmodelloader.target_select.title"));
        this.subtitle = Component.translatable("gui.foxmodelloader.target_select.subtitle");
        this.primaryLabel = Component.translatable("gui.foxmodelloader.model_panel.roulette");
    }

    public static void open() {
        InputUtil.setScreen(new TargetActionSelectionScreen());
        if (NetworkHandler.isClientConnected()) {
            NetworkHandler.sendToServer(new C2SRequestFakePlayerListPacket());
        }
    }

    @Override
    protected void init() {
        relayout();
        clearWidgets();
        computeGeometry();
        this.searchBox = new EditBox(this.font, searchX + 6, searchY + (SEARCH_H - 8) / 2,
                Math.max(40, searchW - 12), 8,
                Component.translatable("gui.foxmodelloader.target_select.search"));
        this.searchBox.setMaxLength(64);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(FoxPalette.TEXT);
        this.searchBox.setHint(Component.translatable("gui.foxmodelloader.target_select.search"));
        this.searchBox.setResponder(value -> {
            this.searchText = value;
            this.page = 0;
            this.selected = -1;
            rebuildVisible();
        });
        this.searchBox.setValue(this.searchText);
        addRenderableWidget(this.searchBox);
        rebuildTargets();
        rebuildVisible();
    }

    private void computeGeometry() {
        this.tableX = bodyLeft();
        this.tableW = Math.max(120, bodyRight() - bodyLeft());
        this.headerY = toolRowY() + 32;
        this.tableY = headerY + HEADER_H;
        this.visibleRows = Math.max(1, (bodyBottom() - tableY) / ROW_H);
        this.searchY = toolRowY();
        this.searchX = bodyLeft() + 28;
        this.searchW = Math.max(120, Math.min(300, tableW - 240));
    }

    @Override
    public void tick() {
        super.tick();
        if (++refreshTicks >= 10) {
            refreshTicks = 0;
            int fingerprint = fingerprint();
            if (fingerprint != lastFingerprint) {
                rebuildTargets();
                rebuildVisible();
            }
        }
    }

    private int fingerprint() {
        int result = FakePlayerListCache.entries().hashCode();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.player != null) {
            for (LivingEntity maid : nearbyMaids(minecraft.level, minecraft.player)) {
                result = 31 * result + maid.getUUID().hashCode();
                result = 31 * result + maidModelId(maid).hashCode();
            }
        }
        return result;
    }

    private static List<LivingEntity> nearbyMaids(ClientLevel level, Player local) {
        return level.getEntitiesOfClass(LivingEntity.class,
                local.getBoundingBox().inflate(64.0), TouhouMaidCompat::isMaidEntity);
    }

    private void rebuildTargets() {
        targets.clear();
        Set<UUID> seen = new HashSet<>();
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        for (FakePlayerListEntry entry : FakePlayerListCache.entries()) {
            if (seen.add(entry.uuid())) {
                String name = entry.displayName().isBlank() ? entry.name() : entry.displayName();
                targets.add(new TargetRow(entry.uuid(), name, true, fakePlayerModelId(level, entry)));
            }
        }

        Player local = minecraft.player;
        if (level != null && local != null) {
            for (LivingEntity maid : nearbyMaids(level, local)) {
                if (seen.add(maid.getUUID())) {
                    targets.add(new TargetRow(maid.getUUID(), maid.getDisplayName().getString(),
                            false, maidModelId(maid)));
                }
            }
        }
        targets.sort(Comparator.comparing(TargetRow::name, String.CASE_INSENSITIVE_ORDER));
        lastFingerprint = fingerprint();
    }

    private static String fakePlayerModelId(ClientLevel level, FakePlayerListEntry entry) {
        Entity entity = level == null ? null : level.getPlayerByUUID(entry.uuid());
        if (entity == null) {
            return entry.modelId() == null ? "" : entry.modelId();
        }
        return PlayerCapability.get(entity).map(PlayerCapability::getModelId)
                .orElse(entry.modelId() == null ? "" : entry.modelId());
    }

    private static String maidModelId(LivingEntity maid) {
        String official = TouhouLittleMaidCompat.getYsmModelId(maid);
        if (official != null && !official.isBlank()) {
            return official;
        }
        return MaidCapability.get(maid).map(MaidCapability::getModelId).orElse("");
    }

    // ----------------------------------------------------------------- render

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        relayout();
        drawPlate(graphics, mouseX, mouseY, List.of(
                Tool.of(FoxIcon.REFRESH_CW,
                        Component.translatable("gui.foxmodelloader.model_panel.refresh"), this::refresh)));
        drawSearchField(graphics);
        drawTable(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        drawTooltip(graphics, mouseX, mouseY);
    }

    private void drawSearchField(GuiGraphics graphics) {
        FoxDraw.roundFill(graphics, searchX, searchY, searchW, SEARCH_H, 3, FoxPalette.SURFACE_3);
        FoxDraw.outline(graphics, searchX, searchY, searchW, SEARCH_H, FoxPalette.OUTLINE);
    }

    private void drawTable(GuiGraphics graphics, int mouseX, int mouseY) {
        int nameCol = tableX + 10;
        int typeCol = tableX + Math.round(tableW * 0.341f);
        int modelCol = tableX + Math.round(tableW * 0.561f);

        FoxDraw.fill(graphics, tableX, headerY, tableW, HEADER_H, FoxPalette.SURFACE_2);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.target_select.column.target"), nameCol,
                headerY + (HEADER_H - 8) / 2, FoxPalette.TEXT_FAINT);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.target_select.column.type"), typeCol,
                headerY + (HEADER_H - 8) / 2, FoxPalette.TEXT_FAINT);
        FoxDraw.text(graphics, this.font,
                Component.translatable("gui.foxmodelloader.target_select.column.model"), modelCol,
                headerY + (HEADER_H - 8) / 2, FoxPalette.TEXT_FAINT);
        FoxDraw.hline(graphics, tableX, headerY + HEADER_H - 1, tableW, FoxPalette.DIVIDER);

        if (visible.isEmpty()) {
            FoxDraw.textCentered(graphics, this.font,
                    Component.translatable("gui.foxmodelloader.target_select.empty"),
                    tableX + tableW / 2, tableY + 30, FoxPalette.TEXT_FAINT);
            return;
        }

        int start = page * visibleRows;
        int end = Math.min(visible.size(), start + visibleRows);
        for (int i = start; i < end; i++) {
            TargetRow row = visible.get(i);
            int rowY = tableY + (i - start) * ROW_H;
            boolean isSelected = i == selected;
            boolean hover = inside(mouseX, mouseY, tableX, rowY, tableW, ROW_H - 1);
            int background = isSelected ? FoxPalette.ACCENT_WASH
                    : hover ? FoxPalette.SURFACE_3
                    : (i % 2 == 0 ? FoxPalette.SURFACE_2 : 0x00000000);
            FoxDraw.fill(graphics, tableX, rowY, tableW, ROW_H - 1, background);
            if (isSelected) {
                FoxDraw.fill(graphics, tableX, rowY, 2, ROW_H - 1, FoxPalette.ACCENT);
            }
            FoxDraw.text(graphics, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            row.name(), Math.max(24, typeCol - nameCol - 16))), nameCol,
                    rowY + (ROW_H - 8) / 2, FoxPalette.TEXT);
            FoxDraw.text(graphics, this.font, Component.translatable(row.fakePlayer()
                            ? "gui.foxmodelloader.target_select.type.fake"
                            : "gui.foxmodelloader.target_select.type.maid"), typeCol,
                    rowY + (ROW_H - 8) / 2, FoxPalette.TEXT_SOFT);
            String model = row.modelId().isBlank()
                    ? Component.translatable("gui.foxmodelloader.target_select.no_model").getString()
                    : row.modelId();
            FoxDraw.text(graphics, this.font, Component.literal(FoxDraw.ellipsize(this.font, model,
                            Math.max(24, tableW - (modelCol - tableX) - 8))), modelCol,
                    rowY + (ROW_H - 8) / 2,
                    row.modelId().isBlank() ? FoxPalette.TEXT_FAINT : FoxPalette.TEXT_SOFT);
            int index = i;
            hit(tableX, rowY, tableW, ROW_H - 1, null, () -> selectRow(index));
        }

        int pageCount = pageCount();
        if (pageCount > 1) {
            FoxDraw.scrollbar(graphics, bodyRight() - 3, tableY, (end - start) * ROW_H,
                    (float) page / (pageCount - 1),
                    (float) visibleRows / visible.size(), false);
        }
    }

    private int pageCount() {
        return Math.max(1, (visible.size() + visibleRows - 1) / visibleRows);
    }

    private void rebuildVisible() {
        visible.clear();
        String query = this.searchText == null ? "" : this.searchText.trim().toLowerCase(Locale.ROOT);
        for (TargetRow row : targets) {
            if (query.isEmpty() || row.name().toLowerCase(Locale.ROOT).contains(query)) {
                visible.add(row);
            }
        }
        this.page = Mth.clamp(this.page, 0, Math.max(0, pageCount() - 1));
        if (this.selected >= visible.size()) {
            this.selected = -1;
        }
    }

    private void refresh() {
        this.page = 0;
        this.selected = -1;
        rebuildTargets();
        rebuildVisible();
        if (NetworkHandler.isClientConnected()) {
            NetworkHandler.sendToServer(new C2SRequestFakePlayerListPacket());
        }
    }

    // ---------------------------------------------------------------- actions

    private void selectRow(int index) {
        if (index < 0 || index >= visible.size()) {
            return;
        }
        if (index == this.selected) {
            openActionWheel(visible.get(index));
            return;
        }
        this.selected = index;
    }

    @Override
    protected void onPrimary() {
        if (this.selected >= 0 && this.selected < visible.size()) {
            openActionWheel(visible.get(this.selected));
        }
    }

    private void openActionWheel(TargetRow row) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Entity entity = resolve(level, row);
        if (entity == null) {
            fail("gui.foxmodelloader.target_select.error.unloaded");
            return;
        }
        if (row.fakePlayer()) {
            PlayerCapability.get(entity).ifPresentOrElse(
                    cap -> openRoulette(cap.getModelId(), cap.getModelAssembly(), cap),
                    () -> fail("gui.foxmodelloader.target_select.error.fake_cap"));
        } else {
            MaidCapability.get(entity).ifPresentOrElse(
                    cap -> openRoulette(cap.getModelId(), cap.getModelAssembly(), cap),
                    () -> fail("gui.foxmodelloader.target_select.error.maid_cap"));
        }
    }

    private static Entity resolve(ClientLevel level, TargetRow row) {
        if (level == null) {
            return null;
        }
        if (row.fakePlayer()) {
            return level.getPlayerByUUID(row.uuid());
        }
        Player local = Minecraft.getInstance().player;
        if (local == null) {
            return null;
        }
        List<LivingEntity> maids = level.getEntitiesOfClass(
                LivingEntity.class,
                local.getBoundingBox().inflate(96.0),
                entity -> row.uuid().equals(entity.getUUID()) && TouhouMaidCompat.isMaidEntity(entity));
        return maids.isEmpty() ? null : maids.get(0);
    }

    private void openRoulette(String modelId, com.micaftic.morpher.client.model.ModelAssembly assembly,
                              com.micaftic.morpher.geckolib3.core.AnimatableEntity<?> target) {
        if (assembly == null || assembly.getModelData().getModelProperties().getExtraAnimation().isEmpty()) {
            fail("gui.foxmodelloader.target_select.error.no_actions");
            return;
        }
        InputUtil.setScreen(new UnifiedRouletteScreen(modelId, assembly, target));
    }

    private void fail(String messageKey) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.translatable(
                    "gui.foxmodelloader.target_select.prefix", Component.translatable(messageKey)));
        }
    }

    // ----------------------------------------------------------------- scroll

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, tableX, tableY, tableW, bodyBottom() - tableY)) {
            int pageCount = pageCount();
            if (pageCount > 1) {
                this.page = Mth.clamp(this.page + (scrollY > 0 ? -1 : 1), 0, pageCount - 1);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private record TargetRow(UUID uuid, String name, boolean fakePlayer, String modelId) {
    }
}
