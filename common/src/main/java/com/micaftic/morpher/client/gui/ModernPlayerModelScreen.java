package com.micaftic.morpher.client.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

import com.micaftic.morpher.client.ClientModelManager;
import com.micaftic.morpher.client.PrivacyMode;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxScreen;
import com.micaftic.morpher.client.gui.design.FoxShell;
import com.micaftic.morpher.client.gui.design.FoxTab;
import com.micaftic.morpher.client.gui.resource.ModelRepoEntry;
import com.micaftic.morpher.client.model.ModelAssembly;
import com.micaftic.morpher.client.renderer.RendererManager;
import com.micaftic.morpher.client.renderer.ModelPreviewRenderer;
import com.micaftic.morpher.client.entity.PlayerPreviewEntity;
import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.fakeplayer.FakePlayerListCache;
import com.micaftic.morpher.fakeplayer.FakePlayerListEntry;
import com.micaftic.morpher.network.NetworkHandler;
import com.micaftic.morpher.network.message.C2SRequestFakePlayerListPacket;
import com.micaftic.morpher.network.message.C2SRequestFakePlayerModelPacket;
import com.micaftic.morpher.resource.models.AuthorInfo;
import com.micaftic.morpher.resource.models.Metadata;
import com.micaftic.morpher.util.InputUtil;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The Fox model workspace (boards 01-06, 08-10, 25-28): a single screen with an icon rail for
 * models, fake players, the resource station and settings.
 *
 * <p>Fake-player appearance management used to live in two separate screens. The design set does
 * not define a standalone fake-player application panel, so it is merged here as a first-level
 * rail entry: the list of loaded fake players and the model picker for the selected one are two
 * views of the same tab.</p>
 */
public class ModernPlayerModelScreen extends FoxScreen implements FoxModelGrid.Host {
    private static final java.util.Map<String, ModelPanelState> STATE_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final int STATE_CACHE_LIMIT = 64;

    final ModelPanelState STATE;
    private final String stateKeyValue;
    final ModernPlayerModelScreenController controller;

    private final FoxModelGrid grid = new FoxModelGrid(this);
    private final ModelScreenSettings settingsSection = new ModelScreenSettings(this);
    private final ModelScreenResource resourceSection = new ModelScreenResource(this);
    private final ModelScreenPanels panelsSection = new ModelScreenPanels(this);

    private final Set<String> selectedModelIds = new java.util.LinkedHashSet<>();
    private final PlayerPreviewEntity previewEntity = new PlayerPreviewEntity();
    private final BiConsumer<String, String> modelSelectionTarget;

    private EditBox modelSearchBox;
    EditBox resourceSearchBox;
    EditBox siteEditBox;
    EditBox fakeSearchBox;
    EditBox categoryEditBox;
    private String previewModelId = "";
    private String previewTextureId = "";
    private String pendingModelApplyId;
    private long lastWarmLocalCardMillis;
    private net.minecraft.client.gui.screens.Screen returnScreen;
    private boolean rememberPlayerSelection;
    private Component status = Component.empty();
    private ChatFormatting statusColor = ChatFormatting.GRAY;

    public ModernPlayerModelScreen() {
        this((BiConsumer<String, String>) null, "self");
    }

    public ModernPlayerModelScreen(BiConsumer<String, String> modelSelectionTarget) {
        this(modelSelectionTarget, "self");
    }

    public ModernPlayerModelScreen(BiConsumer<String, String> modelSelectionTarget, String stateKey) {
        super(Component.translatable("key.foxmodelloader.player_model.desc"));
        this.modelSelectionTarget = modelSelectionTarget;
        this.rememberPlayerSelection = modelSelectionTarget == null;
        this.STATE = resolveState(stateKey);
        this.stateKeyValue = stateKey == null || stateKey.isBlank() ? "self" : stateKey;
        this.controller = new ModernPlayerModelScreenController(this.STATE,
                new ModernPlayerModelScreenController.Host() {
                    @Override
                    public void postStatus(Component component, ChatFormatting color) {
                        setStatus(component, color);
                    }

                    @Override
                    public void postResourceStatus(Component component, ChatFormatting color) {
                        setStatus(component, color);
                    }

                    @Override
                    public void requestRerender() {
                        ModernPlayerModelScreen.this.rebuildWidgets();
                    }
                });
    }

    public ModernPlayerModelScreen(net.minecraft.client.gui.screens.Screen parent,
                                   BiConsumer<String, String> onSelect, String stateKey) {
        this(onSelect, stateKey);
        this.returnScreen = parent;
    }

    public ModernPlayerModelScreen(ModelPanelState.Tab tab) {
        this((BiConsumer<String, String>) null, "self");
        STATE.activeTab = tab;
        if (tab == ModelPanelState.Tab.RESOURCE) {
            STATE.resourceLoaded = false;
        }
    }

    public ModernPlayerModelScreen(ModelPanelState.Tab tab, String stateKey) {
        this((BiConsumer<String, String>) null, stateKey);
        STATE.activeTab = tab;
        if (tab == ModelPanelState.Tab.RESOURCE) {
            STATE.resourceLoaded = false;
        }
    }

    public static ModernPlayerModelScreen resourceStation() {
        return new ModernPlayerModelScreen(ModelPanelState.Tab.RESOURCE, "resource");
    }

    public static ModernPlayerModelScreen settings() {
        return new ModernPlayerModelScreen(ModelPanelState.Tab.SETTINGS, "self");
    }

    /** Settings reached from a loader config button: closes back to the parent screen. */
    public static ModernPlayerModelScreen settings(net.minecraft.client.gui.screens.Screen parent) {
        ModernPlayerModelScreen screen = settings();
        screen.returnScreen = parent;
        return screen;
    }

    /** Resource station reached from a loader entry point. */
    public static ModernPlayerModelScreen resourceStation(net.minecraft.client.gui.screens.Screen parent) {
        ModernPlayerModelScreen screen = resourceStation();
        screen.returnScreen = parent;
        return screen;
    }

    /** Downloads page reached from a loader entry point. */
    public static ModernPlayerModelScreen downloads(net.minecraft.client.gui.screens.Screen parent) {
        ModernPlayerModelScreen screen = downloads();
        screen.returnScreen = parent;
        return screen;
    }

    @Override
    public void onClose() {
        if (returnScreen != null) {
            com.micaftic.morpher.util.InputUtil.setScreen(returnScreen);
            return;
        }
        super.onClose();
    }

    public static ModernPlayerModelScreen downloads() {
        ModernPlayerModelScreen screen = new ModernPlayerModelScreen(ModelPanelState.Tab.RESOURCE,
                "resource");
        screen.STATE.resourcePage = ModelPanelState.ResourcePage.DOWNLOADS;
        return screen;
    }

    /** Opens the merged fake-player tab. */
    public static ModernPlayerModelScreen fakePlayers() {
        ModernPlayerModelScreen screen = new ModernPlayerModelScreen(ModelPanelState.Tab.FAKE_PLAYERS,
                "fake-players");
        InputUtil.setScreen(screen);
        FakePlayerListCache.replace(List.of());
        NetworkHandler.sendToServer(new C2SRequestFakePlayerListPacket());
        return screen;
    }

    private static ModelPanelState resolveState(String stateKey) {
        if (STATE_CACHE.size() > STATE_CACHE_LIMIT) {
            STATE_CACHE.clear();
        }
        return STATE_CACHE.computeIfAbsent(stateKey == null || stateKey.isBlank() ? "self" : stateKey,
                key -> new ModelPanelState());
    }

    public String stateKey() {
        return stateKeyValue;
    }

    public java.util.Map<String, Object> stateSnapshot() {
        return STATE.devSnapshot();
    }

    public boolean shouldRememberPlayerSelection() {
        return rememberPlayerSelection;
    }

    public void setRememberPlayerSelection(boolean value) {
        this.rememberPlayerSelection = value;
    }

    public void postStatus(Component component, ChatFormatting color) {
        setStatus(component, color);
    }

    public void postResourceStatus(Component component, ChatFormatting color) {
        setStatus(component, color);
    }

    public void requestRerender() {
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ setup

    @Override
    protected void init() {
        clearWidgets();
        relayout();
        this.modelSearchBox = null;
        this.resourceSearchBox = null;
        this.siteEditBox = null;
        this.fakeSearchBox = null;
        this.categoryEditBox = null;
        int searchH = 16;
        switch (STATE.activeTab) {
            case MODEL, FAKE_PLAYERS -> {
                boolean fakeList = STATE.activeTab == ModelPanelState.Tab.FAKE_PLAYERS
                        && isFakeListView();
                if (!fakeList) {
                    this.modelSearchBox = new EditBox(this.font, shell.contentX,
                            shell.toolbarY + 3, searchWidth(), searchH,
                            Component.translatable("gui.foxmodelloader.model_panel.search"));
                    this.modelSearchBox.setMaxLength(256);
                    this.modelSearchBox.setValue(STATE.modelSearchText);
                    this.modelSearchBox.setTextColor(FoxPalette.TEXT);
                    this.modelSearchBox.setBordered(false);
                    addWidget(this.modelSearchBox);
                } else {
                    this.fakeSearchBox = new EditBox(this.font, shell.contentX,
                            shell.toolbarY + 3, searchWidth(), searchH,
                            Component.translatable("gui.foxmodelloader.model_panel.search"));
                    this.fakeSearchBox.setMaxLength(256);
                    this.fakeSearchBox.setValue(STATE.fakeSearchText);
                    this.fakeSearchBox.setTextColor(FoxPalette.TEXT);
                    this.fakeSearchBox.setBordered(false);
                    addWidget(this.fakeSearchBox);
                }
            }
            case RESOURCE -> {
                if (STATE.resourcePage == ModelPanelState.ResourcePage.BROWSE) {
                    this.resourceSearchBox = new EditBox(this.font, shell.contentX,
                            shell.toolbarY + 3, searchWidth(), searchH,
                            Component.translatable("gui.foxmodelloader.resource_station.search"));
                    this.resourceSearchBox.setMaxLength(256);
                    this.resourceSearchBox.setValue(STATE.resourceSearchText);
                    this.resourceSearchBox.setTextColor(FoxPalette.TEXT);
                    this.resourceSearchBox.setBordered(false);
                    addWidget(this.resourceSearchBox);
                    if (!STATE.resourceLoaded && !STATE.resourceLoading) {
                        controller.refreshResources(false);
                    }
                } else if (STATE.resourcePage == ModelPanelState.ResourcePage.SITES) {
                    this.siteEditBox = new EditBox(this.font, shell.contentX + 8,
                            shell.bodyTop + 15, shell.contentW - 140, searchH,
                            Component.translatable("gui.foxmodelloader.model_panel.url"));
                    this.siteEditBox.setMaxLength(2048);
                    this.siteEditBox.setValue(STATE.siteEditText.isBlank()
                            ? controller.selectedSite() : STATE.siteEditText);
                    this.siteEditBox.setTextColor(FoxPalette.TEXT);
                    this.siteEditBox.setBordered(false);
                    addWidget(this.siteEditBox);
                }
            }
            default -> {
            }
        }
        if (STATE.secondaryPanel == ModelPanelState.SecondaryPanel.CATEGORIES) {
            this.categoryEditBox = new EditBox(this.font, shell.contentX + 8,
                    shell.bodyTop + 11, shell.contentW - 48, 16,
                    Component.translatable("gui.foxmodelloader.model_panel.category"));
            this.categoryEditBox.setMaxLength(160);
            this.categoryEditBox.setValue(STATE.categoryEditText);
            this.categoryEditBox.setTextColor(FoxPalette.TEXT);
            this.categoryEditBox.setBordered(false);
            addWidget(this.categoryEditBox);
        }
    }

    private int searchWidth() {
        return Math.min(260, Math.max(120, shell.contentW / 3));
    }

    @Override
    public void removed() {
        controller.invalidateGeneration();
        controller.cancelPicking();
        grid.dispose();
        try {
            previewEntity.resetModel();
        } catch (Exception ignored) {
        }
        STATE.secondaryPanel = ModelPanelState.SecondaryPanel.NONE;
        super.removed();
    }

    @Override
    public void tick() {
        super.tick();
        controller.tickDownloads();
        controller.pollImports();
        if (pendingModelApplyId != null) {
            String pendingId = pendingModelApplyId;
            ModelAssembly ready = controller.residentAssemblyOrNull(pendingId);
            if (ready != null) {
                pendingModelApplyId = null;
                if (pendingId.equals(STATE.selectedModelId)) {
                    STATE.selectedTextureId = selectedTextureOrDefault(ready);
                    applyModelAndTexture(pendingId, STATE.selectedTextureId, ready);
                }
            }
        }
        if (modelSearchBox != null && !Objects.equals(STATE.modelSearchText, modelSearchBox.getValue())) {
            STATE.modelSearchText = modelSearchBox.getValue();
            STATE.modelScroll = 0;
        }
        if (resourceSearchBox != null
                && !Objects.equals(STATE.resourceSearchText, resourceSearchBox.getValue())) {
            STATE.resourceSearchText = resourceSearchBox.getValue();
            STATE.resourceScroll = 0;
        }
        if (fakeSearchBox != null && !Objects.equals(STATE.fakeSearchText, fakeSearchBox.getValue())) {
            STATE.fakeSearchText = fakeSearchBox.getValue();
            STATE.fakeScroll = 0;
        }
        if (siteEditBox != null) {
            STATE.siteEditText = siteEditBox.getValue();
        }
        if (categoryEditBox != null) {
            STATE.categoryEditText = categoryEditBox.getValue();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = scrollY > 0 ? -1 : scrollY < 0 ? 1 : 0;
        if (step == 0 || shell == null) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (STATE.secondaryPanel == ModelPanelState.SecondaryPanel.CONFIRM) {
            return true;
        }
        if (STATE.textureMenuOpen) {
            STATE.textureMenuScroll = Math.max(0, STATE.textureMenuScroll + step);
            return true;
        }
        switch (STATE.activeTab) {
            case MODEL -> STATE.modelScroll = Math.max(0, STATE.modelScroll + step);
            case FAKE_PLAYERS -> {
                if (isFakeListView()) {
                    STATE.fakeScroll = Math.max(0, STATE.fakeScroll + step);
                } else {
                    STATE.modelScroll = Math.max(0, STATE.modelScroll + step);
                }
            }
            case RESOURCE -> {
                if (STATE.resourcePage == ModelPanelState.ResourcePage.BROWSE) {
                    STATE.resourceScroll = Math.max(0, STATE.resourceScroll + step);
                } else if (STATE.resourcePage == ModelPanelState.ResourcePage.SITES) {
                    STATE.sitesScroll = Math.max(0, STATE.sitesScroll + step);
                }
            }
            case SETTINGS -> STATE.settingsScroll =
                    Math.max(0, STATE.settingsScroll + step * 34);
        }
        return true;
    }

    @Override
    public void onFilesDrop(List<java.nio.file.Path> paths) {
        if (paths == null || paths.isEmpty()) {
            return;
        }
        STATE.activeTab = ModelPanelState.Tab.MODEL;
        STATE.secondaryPanel = ModelPanelState.SecondaryPanel.IMPORT;
        for (java.nio.file.Path path : paths) {
            controller.enqueueImportPath(path);
        }
        controller.startNextImportIfIdle();
        rebuildWidgets();
    }

    // ----------------------------------------------------------------- render

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        Component title = tabTitle();
        Component meta = tabMeta();
        this.statusRight = tabStatus();
        // 页脚每帧重置：否则切到不带页脚的标签（设置/资源）会残留上一个标签的提示与页码。
        this.footerLeft = Component.empty();
        this.footerCenter = Component.empty();
        this.footerRight = Component.empty();
        drawChrome(g, mouseX, mouseY, title, meta);
        int bodyMouseX = STATE.secondaryPanel == ModelPanelState.SecondaryPanel.NONE ? mouseX : -1;
        int bodyMouseY = STATE.secondaryPanel == ModelPanelState.SecondaryPanel.NONE ? mouseY : -1;
        // 导入 / 分类是整页二级页面：底下那一版模型页不再画（否则半透明浮层会透出网格缩略图，
        // 网格的命中区也还挂着，看着像"盖在上面"而不是进了新页面）。CONFIRM 是弹窗，仍需底图。
        boolean fullPageOverlay = STATE.secondaryPanel == ModelPanelState.SecondaryPanel.IMPORT
                || STATE.secondaryPanel == ModelPanelState.SecondaryPanel.CATEGORIES;
        if (!fullPageOverlay) {
            switch (STATE.activeTab) {
                case MODEL -> renderModelTab(g, bodyMouseX, bodyMouseY, false);
                case FAKE_PLAYERS -> {
                    if (isFakeListView()) {
                        renderFakeList(g, bodyMouseX, bodyMouseY);
                    } else {
                        renderModelTab(g, bodyMouseX, bodyMouseY, true);
                    }
                }
                case RESOURCE -> resourceSection.render(g, bodyMouseX, bodyMouseY);
                case SETTINGS -> settingsSection.render(g, bodyMouseX, bodyMouseY);
            }
        }
        drawFooter(g);
        panelsSection.renderOverlay(g, mouseX, mouseY);
        if (STATE.secondaryPanel == ModelPanelState.SecondaryPanel.NONE) {
            drawTooltip(g, mouseX, mouseY);
        }
    }

    private Component tabTitle() {
        return switch (STATE.activeTab) {
            case MODEL -> Component.translatable("gui.foxmodelloader.model_panel.local_models");
            case FAKE_PLAYERS -> Component.translatable(isFakeListView()
                    ? "gui.foxmodelloader.model_panel.fake_players"
                    : "gui.foxmodelloader.model_panel.fake_picker");
            case RESOURCE -> switch (STATE.resourcePage) {
                case SITES -> Component.translatable("gui.foxmodelloader.model_panel.sites");
                case DOWNLOADS -> Component.translatable("gui.foxmodelloader.model_panel.downloads");
                default -> Component.translatable("gui.foxmodelloader.resource_station.title");
            };
            case SETTINGS -> Component.translatable("gui.foxmodelloader.model_panel.settings");
        };
    }

    private Component tabMeta() {
        return switch (STATE.activeTab) {
            case MODEL -> Component.translatable("gui.foxmodelloader.model_panel.folder_meta",
                    STATE.currentPath.isBlank() ? "/" : "/" + STATE.currentPath);
            case FAKE_PLAYERS -> isFakeListView()
                    ? Component.translatable("gui.foxmodelloader.model_panel.fake_meta")
                    : Component.translatable("gui.foxmodelloader.model_panel.fake_target",
                            STATE.fakeTargetName);
            case RESOURCE -> STATE.resourcePage == ModelPanelState.ResourcePage.BROWSE
                    ? Component.translatable("gui.foxmodelloader.model_panel.resource_meta",
                            controller.selectedSite())
                    : Component.empty();
            case SETTINGS -> Component.empty();
        };
    }

    private Component tabStatus() {
        return switch (STATE.activeTab) {
            case MODEL -> Component.translatable("gui.foxmodelloader.model_panel.applied",
                    appliedModelName());
            case FAKE_PLAYERS -> isFakeListView() ? Component.empty()
                    : Component.translatable("gui.foxmodelloader.model_panel.fake_applied",
                            STATE.fakeTargetName, appliedModelName());
            default -> Component.empty();
        };
    }

    private String appliedModelName() {
        String modelId = STATE.selectedModelId;
        if (modelId == null || modelId.isBlank()) {
            return Component.translatable("gui.foxmodelloader.model_panel.none").getString();
        }
        return displayName(modelId, controller.assemblyOrNull(modelId));
    }

    // ------------------------------------------------------------- model tab

    private void renderModelTab(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean forFake) {
        int x = shell.contentX;
        int top = shell.bodyTop;
        int bodyH = shell.bodyHeight();
        int detailW = shell.detailWidth();
        int gridW = detailW == 0 ? shell.contentW : shell.contentW - detailW - 12;

        renderModelToolbar(g, mouseX, mouseY, forFake);

        List<ModelEntry> entries = collectModelEntries(forFake);
        boolean listMode = pickerStyle() == ModelPickerLayout.Style.LIST;
        int cardsPerPage = listMode ? FoxModelGrid.listCapacity(gridW, bodyH)
                : Math.max(1, ModelPickerLayout.cards(gridW, bodyH).capacity());
        int pages = Math.max(1, (entries.size() + cardsPerPage - 1) / cardsPerPage);
        STATE.modelScroll = Math.max(0, Math.min(pages - 1, STATE.modelScroll));
        int pageStart = STATE.modelScroll * cardsPerPage;
        warmLocalCards(entries, pageStart, cardsPerPage);
        ModelPickerLayout.Cards cards = ModelPickerLayout.cards(gridW, bodyH);
        if (listMode) {
            grid.renderList(g, mouseX, mouseY, x, top, gridW, bodyH, entries, STATE.modelScroll);
        } else {
            grid.render(g, mouseX, mouseY, x, top, gridW, bodyH, entries, STATE.modelScroll);
        }
        if (detailW > 0) {
            renderDetail(g, mouseX, mouseY, x + gridW + 12, top, detailW, bodyH);
        }
        if (forFake) {
            footerLeft = Component.translatable("gui.foxmodelloader.model_panel.fake_footer",
                    STATE.fakeTargetName);
        } else {
            footerLeft = STATE.multiSelectMode
                    ? Component.translatable("gui.foxmodelloader.model_panel.selected_count",
                            selectedModelIds.size())
                    : Component.translatable("gui.foxmodelloader.model_panel.current", appliedModelName());
        }
        footerCenter = pager(cards, pages);
        footerRight = Component.translatable("gui.foxmodelloader.model_panel.hint_nav");
        registerPagerHits(cards, pages);
    }

    private Component pager(ModelPickerLayout.Cards cards, int pages) {
        return Component.literal("‹   " + (STATE.modelScroll + 1) + " / " + pages + "   ›");
    }

    private void registerPagerHits(ModelPickerLayout.Cards cards, int pages) {
        int centerX = shell.contentX + shell.contentW / 2;
        int y = shell.footerY;
        int w = this.font.width(pager(cards, pages));
        int left = centerX - w / 2;
        registerHit(left, y - 3, 14, 14, null, () -> {
            STATE.modelScroll = Math.max(0, STATE.modelScroll - 1);
        });
        registerHit(left + w - 14, y - 3, 14, 14, null, () -> {
            STATE.modelScroll = Math.min(pages - 1, STATE.modelScroll + 1);
        });
    }

    private int toolCursorX;
    private int toolCursorY;
    private int toolCursorRow;

    private void renderModelToolbar(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean forFake) {
        int x = shell.contentX;
        int y = shell.toolbarY;
        int h = shell.toolbarH;
        int searchW = searchWidth();
        if (modelSearchBox != null) {
            FoxDraw.surface(g, x, y, searchW, h, FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_2,
                    FoxPalette.OUTLINE);
            modelSearchBox.setX(x);
            modelSearchBox.setY(y + (h - 16) / 2);
            modelSearchBox.setWidth(searchW);
            modelSearchBox.extractWidgetRenderState(g);
        }
        toolCursorX = x + searchW + 8;
        toolCursorY = y;
        toolCursorRow = 0;
        toolButton(g, mouseX, mouseY, FoxIcon.REFRESH_CW,
                "gui.foxmodelloader.model_panel.refresh",
                () -> controller.reloadLocalModels(c -> setStatus(c, ChatFormatting.GRAY)));
        toolButton(g, mouseX, mouseY, FoxIcon.LIST_FILTER,
                "gui.foxmodelloader.model_panel.categories",
                () -> openSecondary(ModelPanelState.SecondaryPanel.CATEGORIES));
        toolButtonGroup(g, mouseX, mouseY, FoxIcon.LAYOUT_GRID,
                "gui.foxmodelloader.model_panel.filter.all",
                () -> setModelFilter(ModelPanelState.ModelFilter.ALL));
        toolButton(g, mouseX, mouseY, FoxIcon.STAR,
                "gui.foxmodelloader.model_panel.filter.favorite",
                () -> setModelFilter(ModelPanelState.ModelFilter.STAR));
        toolButton(g, mouseX, mouseY, FoxIcon.STAR_OFF,
                "gui.foxmodelloader.model_panel.filter.unfavorite",
                () -> setModelFilter(ModelPanelState.ModelFilter.ALL));
        toolButton(g, mouseX, mouseY, FoxIcon.CHECK,
                "gui.foxmodelloader.model_panel.filter.auth",
                () -> setModelFilter(ModelPanelState.ModelFilter.AUTH));
        toolButtonGroup(g, mouseX, mouseY, FoxIcon.FILE_INPUT,
                "gui.foxmodelloader.model_panel.import",
                () -> openSecondary(ModelPanelState.SecondaryPanel.IMPORT));
        toolButton(g, mouseX, mouseY, FoxIcon.FOLDER_OPEN,
                "gui.foxmodelloader.model_panel.open_folder", this::openModelFolder);
        toolButton(g, mouseX, mouseY, FoxIcon.SQUARE_CHECK,
                "gui.foxmodelloader.model_panel.multi_select", this::toggleMultiSelect);
        toolButtonGroup(g, mouseX, mouseY, FoxIcon.ELLIPSIS,
                "gui.foxmodelloader.model_panel.more", this::openModelActions);
        toolButton(g, mouseX, mouseY, FoxIcon.CIRCLE_DOT,
                "gui.foxmodelloader.model_panel.roulette", this::openRoulette);
    }

    private void toolButton(GuiGraphicsExtractor g, int mouseX, int mouseY, FoxIcon icon, String tooltipKey,
                            Runnable action) {
        toolButtonInternal(g, mouseX, mouseY, icon, tooltipKey, action, 0);
    }

    private void toolButtonGroup(GuiGraphicsExtractor g, int mouseX, int mouseY, FoxIcon icon,
                                 String tooltipKey, Runnable action) {
        toolButtonInternal(g, mouseX, mouseY, icon, tooltipKey, action, 6);
    }

    /**
     * Places one toolbar button at the wrapping cursor. When the shell reserved a second toolbar
     * row, buttons flow onto it instead of being dropped, so no action disappears at high GUI
     * scales.
     */
    private void toolButtonInternal(GuiGraphicsExtractor g, int mouseX, int mouseY, FoxIcon icon,
                                    String tooltipKey, Runnable action, int leadingGap) {
        int h = shell.toolbarH;
        int gap = 4;
        toolCursorX += leadingGap;
        if (toolCursorX + h > shell.rightEdge && toolCursorRow + 1 < shell.toolbarRows) {
            toolCursorRow++;
            toolCursorX = shell.contentX;
            toolCursorY = shell.toolbarY + toolCursorRow * (h + 3);
        }
        boolean hover = mouseX >= toolCursorX && mouseX < toolCursorX + h && mouseY >= toolCursorY
                && mouseY < toolCursorY + h;
        boolean selected = isToolActive(tooltipKey);
        FoxDraw.iconButton(g, icon, toolCursorX, toolCursorY, h, hover, selected);
        registerHit(toolCursorX, toolCursorY, h, h, Component.translatable(tooltipKey), action);
        toolCursorX += h + gap;
    }

    private boolean isToolActive(String tooltipKey) {
        return switch (tooltipKey) {
            case "gui.foxmodelloader.model_panel.filter.all" ->
                    STATE.modelFilter == ModelPanelState.ModelFilter.ALL;
            case "gui.foxmodelloader.model_panel.filter.favorite" ->
                    STATE.modelFilter == ModelPanelState.ModelFilter.STAR;
            case "gui.foxmodelloader.model_panel.filter.auth" ->
                    STATE.modelFilter == ModelPanelState.ModelFilter.AUTH;
            case "gui.foxmodelloader.model_panel.multi_select" -> STATE.multiSelectMode;
            default -> false;
        };
    }

    private void setModelFilter(ModelPanelState.ModelFilter filter) {
        STATE.modelFilter = filter;
        STATE.modelScroll = 0;
    }

    private void toggleMultiSelect() {
        STATE.multiSelectMode = !STATE.multiSelectMode;
        if (!STATE.multiSelectMode) {
            selectedModelIds.clear();
        }
    }

    private void openModelActions() {
        if (STATE.multiSelectMode && !selectedModelIds.isEmpty()) {
            STATE.secondaryPanel = ModelPanelState.SecondaryPanel.CONFIRM;
        } else if (!STATE.selectedModelId.isBlank()) {
            openSelectedModelSettings();
        }
    }

    // ---------------------------------------------------------------- detail

    private void renderDetail(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, int h) {
        FoxDraw.surface(g, x, y, w, h, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        FoxDraw.text(g, this.font, Component.translatable("gui.foxmodelloader.model_panel.preview"),
                x + 8, y + 8, FoxPalette.TEXT_SOFT);
        int previewTop = y + 22;
        int previewH = Math.max(60, Math.round(h * 0.53f));
        ModelAssembly assembly = selectedAssembly();
        renderPreview(g, assembly, STATE.selectedModelId, x + 4, previewTop, w - 8, previewH,
                mouseX, mouseY);
        int nameY = previewTop + previewH + 2;
        // 1.25 倍字号：省略宽度必须按缩放折算，否则长名字（如「Furina de Fontaine（…）」）会冲出面板。
        FoxDraw.textScaled(g, this.font,
                Component.literal(FoxDraw.ellipsize(this.font, assembly == null
                        ? Component.translatable("gui.foxmodelloader.model_panel.select_model")
                                .getString()
                        : displayName(STATE.selectedModelId, assembly), (int) ((w - 22) / 1.25f))),
                x + 8, nameY, 1.25f, FoxPalette.TEXT);
        if (assembly != null) {
            FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            modelSubtitle(STATE.selectedModelId, assembly), w - 20)), x + 8,
                    nameY + 16, FoxPalette.TEXT_SOFT);
            boolean starred = starModels().contains(STATE.selectedModelId);
            boolean starHover = mouseX >= x + 4 && mouseX < x + w - 4 && mouseY >= nameY + 28
                    && mouseY < nameY + 42;
            FoxDraw.icon(g, starred ? FoxIcon.STAR : FoxIcon.STAR_OFF, x + 8, nameY + 30, 10,
                    starred ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
            FoxDraw.text(g, this.font, Component.translatable(starred
                            ? "gui.foxmodelloader.model_panel.starred"
                            : "gui.foxmodelloader.model_panel.star"), x + 22, nameY + 30,
                    starHover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
            registerHit(x + 4, nameY + 26, w - 8, 16, null, this::toggleSelectedStar);
        }

        // 详情栏：材质下拉（列表）+ 不再放"应用模型"按钮 —— 单击卡片即应用，按钮多余。
        int materialH = 20;
        int materialY = y + h - materialH - 6;
        if (assembly != null && materialY > nameY + 40) {
            Component material = Component.translatable("gui.foxmodelloader.model_panel.texture",
                    selectedTextureOrDefault(assembly));
            boolean hover = mouseX >= x + 4 && mouseX < x + w - 4 && mouseY >= materialY
                    && mouseY < materialY + materialH;
            FoxDraw.dropdown(g, this.font, material, x + 4, materialY, w - 8, materialH, hover,
                    STATE.textureMenuOpen);
            registerHit(x + 4, materialY, w - 8, materialH, null, this::toggleTextureMenu);
            if (STATE.textureMenuOpen) {
                renderTextureMenu(g, mouseX, mouseY, x + 4, materialY, w - 8, materialH, assembly, y);
            }
        } else {
            STATE.textureMenuOpen = false;
        }
    }

    /** 材质下拉：展开时在按钮上方/下方列出该模型的全部材质，点一项即应用。 */
    private void renderTextureMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w,
                                   int rowH, ModelAssembly assembly, int paneTop) {
        List<String> textures = assembly.getTextureNames();
        if (textures.isEmpty()) {
            STATE.textureMenuOpen = false;
            return;
        }
        int visible = Math.min(6, textures.size());
        int itemH = 16;
        int listH = visible * itemH + 6;
        boolean below = y + rowH + listH < this.height - 8;
        int listY = below ? y + rowH + 2 : y - listH - 2;
        int maxScroll = Math.max(0, textures.size() - visible);
        STATE.textureMenuScroll = Math.max(0, Math.min(maxScroll, STATE.textureMenuScroll));
        if (listY < paneTop) {
            listY = paneTop;
        }
        FoxDraw.surface(g, x, listY, w, listH, FoxDraw.RADIUS_CONTROL, FoxPalette.MODAL, 0x2AFFFFFF);
        for (int i = 0; i < visible; i++) {
            int index = STATE.textureMenuScroll + i;
            if (index >= textures.size()) {
                break;
            }
            String name = textures.get(index);
            int itemY = listY + 3 + i * itemH;
            boolean selected = name.equals(selectedTextureOrDefault(assembly));
            boolean hover = mouseX >= x + 2 && mouseX < x + w - 2 && mouseY >= itemY
                    && mouseY < itemY + itemH;
            if (hover) {
                FoxDraw.roundFill(g, x + 2, itemY, w - 4, itemH, 3, FoxPalette.HOVER);
            } else if (selected) {
                FoxDraw.roundFill(g, x + 2, itemY, w - 4, itemH, 3, FoxPalette.ACCENT_WASH);
            }
            FoxDraw.text(g, this.font,
                    Component.literal(FoxDraw.ellipsize(this.font, name, w - 20)), x + 7, itemY + 4,
                    selected ? FoxPalette.ACCENT : hover ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
            registerHit(x + 2, itemY, w - 4, itemH, null, () -> selectTexture(name));
        }
    }

    private void toggleTextureMenu() {
        STATE.textureMenuOpen = !STATE.textureMenuOpen;
        STATE.textureMenuScroll = 0;
    }

    private void selectTexture(String name) {
        STATE.selectedTextureId = name;
        STATE.textureMenuOpen = false;
        applySelectedTexture();
    }

    private void renderPreview(GuiGraphicsExtractor g, ModelAssembly assembly, String modelId, int x, int y,
                               int w, int h, int mouseX, int mouseY) {
        FoxDraw.roundFill(g, x, y, w, h, FoxDraw.RADIUS_CARD, 0x66000000);
        if (assembly == null) {
            FoxDraw.iconCentered(g, FoxIcon.BOX, x, y, w, h, 24, FoxPalette.SURFACE_5);
            return;
        }
        if (assembly.isGltf()) {
            FoxDraw.iconCentered(g, FoxIcon.BOX, x, y, w, h - 12, 24, FoxPalette.TEXT_FAINT);
            FoxDraw.textCentered(g, this.font, Component.literal("glTF"), x + w / 2, y + h - 12,
                    FoxPalette.TEXT_FAINT);
            return;
        }
        String textureId = selectedTextureOrDefault(assembly);
        boolean trimmed = controller.isGpuCacheTrimmed(modelId);
        controller.markModelUsed(modelId);
        if (trimmed || !Objects.equals(previewModelId, modelId)
                || !Objects.equals(previewTextureId, textureId)) {
            try {
                previewEntity.initModelWithTexture(modelId, textureId);
            } catch (Exception ignored) {
            }
            previewModelId = modelId;
            previewTextureId = textureId;
        }
        if (!previewEntity.isModelReady()) {
            FoxDraw.iconCentered(g, FoxIcon.BOX, x, y, w, h, 24, FoxPalette.SURFACE_5);
            return;
        }
        try {
            float scale = Math.max(30.0f, Math.min(62.0f, h * 0.46f));
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            int half = Math.max(24, Math.min(w, h) / 2);
            ModelPreviewRenderer.renderLivingEntityPreview(g, centerX - half, centerY - half,
                    centerX + half, centerY + half, x + w / 2.0f, y + h - 6.0f, scale, 0.0f,
                    previewEntity, RendererManager.getPlayerRenderer(), false, true, mouseX, mouseY);
        } catch (Exception ignored) {
            FoxDraw.iconCentered(g, FoxIcon.BOX, x, y, w, h, 24, FoxPalette.SURFACE_5);
        }
    }

    // -------------------------------------------------------------- fake list

    private boolean isFakeListView() {
        return STATE.activeTab == ModelPanelState.Tab.FAKE_PLAYERS && !STATE.fakePickerOpen;
    }

    private boolean isFakeTarget() {
        return STATE.activeTab == ModelPanelState.Tab.FAKE_PLAYERS && STATE.fakePickerOpen
                && !STATE.fakeTargetUuid.isBlank();
    }

    private List<FakePlayerListEntry> fakeEntries() {
        String query = STATE.fakeSearchText.trim().toLowerCase(Locale.ROOT);
        List<FakePlayerListEntry> out = new ArrayList<>();
        for (FakePlayerListEntry entry : FakePlayerListCache.entries()) {
            if (query.isBlank()) {
                out.add(entry);
            } else {
                String haystack = (entry.name() + " " + entry.displayName() + " " + entry.modelId()
                        + " " + entry.providerId() + " " + entry.uuid()).toLowerCase(Locale.ROOT);
                if (haystack.contains(query)) {
                    out.add(entry);
                }
            }
        }
        return out;
    }

    private void renderFakeList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = shell.contentX;
        int y = shell.toolbarY;
        int h = shell.toolbarH;
        int searchW = searchWidth();
        if (fakeSearchBox != null) {
            FoxDraw.surface(g, x, y, searchW, h, FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_2,
                    FoxPalette.OUTLINE);
            fakeSearchBox.setX(x);
            fakeSearchBox.setY(y + (h - 16) / 2);
            fakeSearchBox.setWidth(searchW);
            fakeSearchBox.extractWidgetRenderState(g);
        }
        toolCursorX = x + searchW + 8;
        toolCursorY = y;
        toolCursorRow = 0;
        toolButton(g, mouseX, mouseY, FoxIcon.REFRESH_CW,
                "gui.foxmodelloader.model_panel.refresh", () -> {
                    FakePlayerListCache.replace(List.of());
                    NetworkHandler.sendToServer(new C2SRequestFakePlayerListPacket());
                });
        toolButtonGroup(g, mouseX, mouseY, FoxIcon.EYE,
                "gui.foxmodelloader.model_panel.fake_scan", () -> {
                });

        int top = shell.bodyTop;
        int bottom = shell.bodyBottom;
        int rowH = 35;
        FoxDraw.roundFill(g, x, top, shell.contentW, 22, FoxDraw.RADIUS_CONTROL,
                FoxPalette.SURFACE_2);
        int[] columns = fakeColumns(x, shell.contentW);
        FoxDraw.text(g, this.font, Component.translatable("gui.foxmodelloader.model_panel.fake"),
                columns[0], top + 7, FoxPalette.TEXT_FAINT);
        FoxDraw.text(g, this.font,
                Component.translatable("gui.foxmodelloader.model_panel.fake_model"), columns[1],
                top + 7, FoxPalette.TEXT_FAINT);
        FoxDraw.text(g, this.font,
                Component.translatable("gui.foxmodelloader.model_panel.fake_dimension"), columns[2],
                top + 7, FoxPalette.TEXT_FAINT);
        FoxDraw.text(g, this.font,
                Component.translatable("gui.foxmodelloader.model_panel.fake_state"), columns[3],
                top + 7, FoxPalette.TEXT_FAINT);

        List<FakePlayerListEntry> entries = fakeEntries();
        int listTop = top + 26;
        int rows = Math.max(1, (bottom - listTop) / rowH);
        int maxScroll = Math.max(0, entries.size() - rows);
        STATE.fakeScroll = Math.max(0, Math.min(maxScroll, STATE.fakeScroll));
        FoxDraw.surface(g, x, listTop, shell.contentW, bottom - listTop, FoxDraw.RADIUS_PANEL,
                FoxPalette.SURFACE_1, FoxPalette.OUTLINE);
        if (entries.isEmpty()) {
            FoxDraw.text(g, this.font,
                    Component.translatable("gui.foxmodelloader.model_panel.fake_empty"), x + 10,
                    listTop + 10, FoxPalette.TEXT_SOFT);
        }
        for (int i = 0; i < rows && STATE.fakeScroll + i < entries.size(); i++) {
            FakePlayerListEntry entry = entries.get(STATE.fakeScroll + i);
            int rowY = listTop + i * rowH;
            boolean selected = entry.uuid().toString().equals(STATE.fakeTargetUuid);
            boolean hover = mouseX >= x && mouseX < x + shell.contentW && mouseY >= rowY
                    && mouseY < rowY + rowH - 1;
            FoxDraw.roundFill(g, x, rowY, shell.contentW, rowH - 1, FoxDraw.RADIUS_CARD,
                    selected ? FoxPalette.SURFACE_3 : hover ? FoxPalette.SURFACE_2 : 0x00000000);
            if (selected) {
                FoxDraw.fill(g, x, rowY, 2, rowH - 1, FoxPalette.ACCENT);
            }
            FoxDraw.text(g, this.font, Component.literal(entry.name()), columns[0],
                    rowY + (rowH - 8) / 2, FoxPalette.TEXT);
            FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            entry.modelId().isBlank() ? "—" : entry.modelId(),
                            columns[2] - columns[1])),
                    columns[1], rowY + (rowH - 8) / 2, FoxPalette.TEXT_SOFT);
            FoxDraw.text(g, this.font, Component.literal(entry.dimensionId()), columns[2],
                    rowY + (rowH - 8) / 2, FoxPalette.TEXT_SOFT);
            FoxDraw.text(g, this.font, Component.translatable(entry.online()
                            ? "gui.foxmodelloader.model_panel.fake_online"
                            : "gui.foxmodelloader.model_panel.fake_offline"), columns[3],
                    rowY + (rowH - 8) / 2,
                    entry.online() ? FoxPalette.TEXT_SOFT : FoxPalette.TEXT_FAINT);
            registerHit(x, rowY, shell.contentW, rowH - 1, null, () -> {
                STATE.fakeTargetUuid = entry.uuid().toString();
                STATE.fakeTargetName = entry.name();
                STATE.selectedModelId = entry.modelId();
                STATE.modelScroll = 0;
            });
        }

        footerLeft = Component.translatable("gui.foxmodelloader.model_panel.fake_count",
                entries.size(), STATE.fakeTargetName.isBlank()
                        ? Component.translatable("gui.foxmodelloader.model_panel.none").getString()
                        : STATE.fakeTargetName);
        footerRight = Component.empty();
        int buttonW = this.font.width(
                Component.translatable("gui.foxmodelloader.model_panel.fake_pick")) + 28;
        int buttonX = shell.rightEdge - buttonW;
        int buttonY = shell.footerY - 4;
        boolean enabled = !STATE.fakeTargetUuid.isBlank();
        boolean hoverButton = mouseX >= buttonX && mouseX < buttonX + buttonW
                && mouseY >= buttonY - 2 && mouseY < buttonY + 16;
        if (enabled) {
            FoxDraw.primaryButton(g, this.font,
                    Component.translatable("gui.foxmodelloader.model_panel.fake_pick"), buttonX,
                    buttonY - 2, buttonW, 18, hoverButton);
            registerHit(buttonX, buttonY - 2, buttonW, 18, null, () -> {
                STATE.fakePickerOpen = true;
                STATE.modelScroll = 0;
                rebuildWidgets();
            });
        }
        FoxDraw.hline(g, shell.contentX, shell.footerY - 7, shell.contentW, FoxPalette.DIVIDER);
    }

    private int[] fakeColumns(int x, int w) {
        return new int[]{x + 10, x + Math.round(w * 0.28f), x + Math.round(w * 0.62f),
                x + Math.round(w * 0.85f)};
    }

    // -------------------------------------------------------------- catalogue

    private List<ModelEntry> collectModelEntries(boolean forFake) {
        List<ModelEntry> out = new ArrayList<>();
        String query = STATE.modelSearchText.trim().toLowerCase(Locale.ROOT);
        boolean searching = !query.isBlank();
        Set<String> folderPaths = new HashSet<>();
        if (!searching) {
            for (String pack : controller.modelPackPaths()) {
                if (isDirectChild(STATE.currentPath, pack)) {
                    String name = pack.substring(STATE.currentPath.length()).replaceAll("/+$", "");
                    if (folderPaths.add(pack)) {
                        out.add(ModelEntry.folder(pack, name));
                    }
                }
            }
            for (String modelId : controller.availableModelIds()) {
                if (!modelId.startsWith(STATE.currentPath)) {
                    continue;
                }
                String rest = modelId.substring(STATE.currentPath.length());
                int slash = rest.indexOf('/');
                if (slash <= 0) {
                    continue;
                }
                String segment = rest.substring(0, slash);
                String folderPath = STATE.currentPath + segment + "/";
                if (folderPaths.add(folderPath)) {
                    out.add(ModelEntry.folder(folderPath, segment));
                }
            }
        }
        Set<String> auth = authModels();
        Set<String> stars = starModels();
        Map<String, ModelAssembly> assemblies = controller.modelAssemblyMap();
        for (Map.Entry<String, ModelAssembly> entry : assemblies.entrySet()) {
            String modelId = entry.getKey();
            ModelAssembly assembly = entry.getValue();
            if (!searching && !isDirectModel(STATE.currentPath, modelId)) {
                continue;
            }
            if (!matchesModelFilter(modelId, assembly, auth, stars)) {
                continue;
            }
            if (searching && !matchesModelSearch(modelId, assembly, query)) {
                continue;
            }
            boolean locked = assembly.getTextureRegistry().isAuthModel() && !auth.contains(modelId);
            out.add(ModelEntry.model(modelId, displayName(modelId, assembly),
                    modelSubtitle(modelId, assembly), locked));
        }
        for (String modelId : controller.availableModelIds()) {
            if (assemblies.containsKey(modelId)) {
                continue;
            }
            if (!searching && !isDirectModel(STATE.currentPath, modelId)) {
                continue;
            }
            if (!STATE.modelFilter.matchesAvailability(controller.isLocalOnlyModel(modelId))) {
                continue;
            }
            boolean authModel = controller.isAuthModel(modelId);
            if (STATE.modelFilter == ModelPanelState.ModelFilter.STAR && !stars.contains(modelId)) {
                continue;
            }
            if (STATE.modelFilter == ModelPanelState.ModelFilter.AUTH && authModel
                    && !auth.contains(modelId)) {
                continue;
            }
            String title = lazyModelDisplayName(modelId);
            if (searching) {
                String needle = query.startsWith("#") ? query.substring(1) : query;
                if (!(modelId + " " + title).toLowerCase(Locale.ROOT).contains(needle)) {
                    continue;
                }
            }
            out.add(ModelEntry.model(modelId, title, Component.translatable(
                    "gui.foxmodelloader.model_panel.model.on_demand").getString(),
                    authModel && !auth.contains(modelId)));
        }
        out.sort(Comparator
                .<ModelEntry, Boolean>comparing(entry -> !stars.contains(entry.modelId()))
                .thenComparing(Comparator.<ModelEntry, Boolean>comparing(ModelEntry::folder)
                        .reversed())
                .thenComparing(entry -> entry.title().toLowerCase(Locale.ROOT)));
        return out;
    }


    private boolean matchesModelFilter(String modelId, ModelAssembly assembly, Set<String> auth,
                                       Set<String> stars) {
        if (!STATE.modelFilter.matchesAvailability(controller.isLocalOnlyModel(modelId))) {
            return false;
        }
        return switch (STATE.modelFilter) {
            case ALL -> true;
            case AUTH -> auth.contains(modelId) || !assembly.getTextureRegistry().isAuthModel();
            case STAR -> stars.contains(modelId);
            case SERVER_AVAILABLE, LOCAL_ONLY -> true;
        };
    }

    private boolean matchesModelSearch(String modelId, ModelAssembly assembly, String query) {
        if (query.startsWith("@")) {
            Metadata metadata = assembly.getModelData() == null ? null
                    : assembly.getModelData().getExtraInfo();
            return authors(metadata).toLowerCase(Locale.ROOT).contains(query.substring(1));
        }
        String haystack = modelId + " " + displayName(modelId, assembly) + " "
                + modelSubtitle(modelId, assembly);
        return haystack.toLowerCase(Locale.ROOT).contains(query.startsWith("#")
                ? query.substring(1) : query);
    }

    private static boolean isDirectChild(String path, String packPath) {
        if (packPath == null || !packPath.startsWith(path) || packPath.equals(path)) {
            return false;
        }
        String rest = packPath.substring(path.length()).replaceAll("/+$", "");
        return !rest.isBlank() && !rest.contains("/");
    }

    private static boolean isDirectModel(String path, String modelId) {
        if (path.isBlank()) {
            return !modelId.contains("/");
        }
        if (!modelId.startsWith(path)) {
            return false;
        }
        String rest = modelId.substring(path.length());
        return !rest.isBlank() && !rest.contains("/");
    }

    // ----------------------------------------------------------------- actions

    @Override
    public void clickEntry(ModelEntry entry) {
        STATE.textureMenuOpen = false;
        if (entry.folder()) {
            STATE.currentPath = entry.modelId();
            STATE.modelScroll = 0;
            return;
        }
        if (STATE.multiSelectMode) {
            if (!selectedModelIds.add(entry.modelId())) {
                selectedModelIds.remove(entry.modelId());
            }
            return;
        }
        STATE.selectedModelId = entry.modelId();
        if (entry.locked()) {
            setStatus(Component.translatable("message.foxmodelloader.model.need_auth"),
                    ChatFormatting.YELLOW);
            return;
        }
        ModelAssembly assembly = controller.residentAssemblyOrNull(entry.modelId());
        if (assembly == null) {
            pendingModelApplyId = entry.modelId();
            controller.prioritizeModelLoad(entry.modelId());
            setStatus(Component.translatable("gui.foxmodelloader.sync_hint.loading"),
                    ChatFormatting.YELLOW);
            return;
        }
        pendingModelApplyId = null;
        STATE.selectedTextureId = selectedTextureOrDefault(assembly);
        if (isFakeTarget()) {
            return;
        }
        applyModelAndTexture(entry.modelId(), STATE.selectedTextureId, assembly);
    }

    /** 设置 → 外观与主题：「显示原生动画卡片」当前值。 */
    boolean nativeCardEnabled() {
        try {
            return GeneralConfig.SHOW_NATIVE_MODEL_CARD == null || GeneralConfig.SHOW_NATIVE_MODEL_CARD.get();
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** 切换「显示原生动画卡片」：开 = 卡片用模型包自带卡面，关 = 统一实时 3D 预览。 */
    void toggleNativeCard() {
        boolean next = !nativeCardEnabled();
        try {
            GeneralConfig.SHOW_NATIVE_MODEL_CARD.set(next);
            GeneralConfig.SHOW_NATIVE_MODEL_CARD.save();
        } catch (Throwable ignored) {
            return;
        }
    }

    private void applySelectedModel() {
        ModelAssembly assembly = selectedAssembly();
        if (assembly == null || STATE.selectedModelId.isBlank()) {
            return;
        }
        applyModelAndTexture(STATE.selectedModelId, selectedTextureOrDefault(assembly), assembly);
    }

    private void applySelectedTexture() {
        ModelAssembly assembly = selectedAssembly();
        if (assembly == null || STATE.selectedModelId.isBlank()) {
            return;
        }
        applyModelAndTexture(STATE.selectedModelId, selectedTextureOrDefault(assembly), assembly);
    }

    void applyModelAndTexture(String modelId, String textureId, ModelAssembly assembly) {
        if (isFakeTarget()) {
            try {
                UUID target = UUID.fromString(STATE.fakeTargetUuid);
                NetworkHandler.sendToServer(new C2SRequestFakePlayerModelPacket(target, modelId,
                        textureId));
                STATE.fakeTargetUuid = "";
                STATE.fakeTargetName = "";
                STATE.fakePickerOpen = false;
                setStatus(Component.translatable("gui.foxmodelloader.model_panel.fake_applied_ok",
                        modelId), ChatFormatting.GREEN);
            } catch (IllegalArgumentException exception) {
                setStatus(Component.translatable("gui.foxmodelloader.model_panel.fake_bad_target"),
                        ChatFormatting.RED);
            }
            return;
        }
        ModernPlayerModelScreenController.ApplyResult result = controller.applyModel(modelId,
                textureId, modelSelectionTarget, rememberPlayerSelection);
        if (result == ModernPlayerModelScreenController.ApplyResult.APPLIED_TO_TARGET
                || result == ModernPlayerModelScreenController.ApplyResult.APPLIED_TO_PLAYER) {
            setStatus(Component.translatable("gui.foxmodelloader.model_panel.applied_model", modelId),
                    ChatFormatting.GREEN);
        }
    }

    private void toggleSelectedStar() {
        controller.toggleStar(STATE.selectedModelId);
    }

    void deleteSelectedModels() {
        Collection<String> models = selectedModelIds.isEmpty() && !STATE.selectedModelId.isBlank()
                ? List.of(STATE.selectedModelId) : new HashSet<>(selectedModelIds);
        if (models.isEmpty()) {
            return;
        }
        setStatus(controller.deleteModels(models));
        selectedModelIds.clear();
        STATE.selectedModelId = "";
        STATE.selectedTextureId = "";
        STATE.multiSelectMode = false;
        STATE.secondaryPanel = ModelPanelState.SecondaryPanel.NONE;
        controller.reloadLocalModels(c -> setStatus(c, ChatFormatting.GRAY));
    }

    void selectAllVisibleModels() {
        for (ModelEntry entry : collectModelEntries(false)) {
            if (!entry.folder() && !entry.locked()) {
                selectedModelIds.add(entry.modelId());
            }
        }
    }

    void clearModelSelection() {
        selectedModelIds.clear();
        STATE.multiSelectMode = false;
    }

    void openSecondary(ModelPanelState.SecondaryPanel panel) {
        STATE.secondaryPanel = panel;
        rebuildWidgets();
    }

    void openSitesPage() {
        STATE.resourcePage = ModelPanelState.ResourcePage.SITES;
        STATE.siteEditText = controller.selectedSite();
        rebuildWidgets();
    }

    void openDownloadsPage() {
        STATE.resourcePage = ModelPanelState.ResourcePage.DOWNLOADS;
        rebuildWidgets();
    }

    void backToBrowse() {
        STATE.resourcePage = ModelPanelState.ResourcePage.BROWSE;
        rebuildWidgets();
    }

    void backFromSecondary() {
        STATE.secondaryPanel = ModelPanelState.SecondaryPanel.NONE;
        rebuildWidgets();
    }

    void refreshResources(boolean manual) {
        controller.refreshResources(manual);
    }

    List<ModelRepoEntry> filteredResources() {
        return controller.filteredResources();
    }

    void enqueueResource(ModelRepoEntry entry) {
        if (controller.enqueueResource(entry)) {
            setStatus(Component.translatable("gui.foxmodelloader.resource_station.queued",
                    entry.name()), ChatFormatting.YELLOW);
        }
    }

    void enqueueSelectedResources() {
        int added = controller.enqueueSelectedResources();
        setStatus(Component.translatable("gui.foxmodelloader.resource_station.queue_added", added),
                added > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
    }

    void toggleResourceMode() {
        controller.toggleMainlandChinaMode();
        STATE.resourceLoaded = false;
        controller.refreshResources(false);
    }

    void selectSite(String url) {
        controller.selectSite(url);
        STATE.siteEditText = url;
        STATE.resourceLoaded = false;
        controller.refreshResources(false);
        rebuildWidgets();
    }

    void saveSite() {
        String url = STATE.siteEditText.trim();
        if (!controller.addSite(url)) {
            return;
        }
        STATE.resourceLoaded = false;
        controller.refreshResources(false);
    }

    void deleteSite() {
        String url = STATE.siteEditText.trim();
        String selected = controller.removeSite(url);
        if (selected == null) {
            setStatus(Component.translatable("gui.foxmodelloader.resource_station.cannot_delete"),
                    ChatFormatting.RED);
            return;
        }
        STATE.siteEditText = selected;
        controller.refreshResources(false);
        rebuildWidgets();
    }

    void openModelFolder() {
        try {
            controller.openModelFolder();
        } catch (Exception exception) {
            setStatus(Component.literal(String.valueOf(exception.getMessage())), ChatFormatting.RED);
        }
    }

    // ------------------------------------------------------------ import flow

    void chooseImportFile() {
        Component error = controller.pickYsmFile();
        if (error != null) {
            setStatus(error, ChatFormatting.RED);
            return;
        }
        controller.startNextImportIfIdle();
    }

    void startImport() {
        controller.startNextImportIfIdle();
        setStatus(Component.translatable("gui.foxmodelloader.model_panel.import.started"),
                ChatFormatting.YELLOW);
    }

    String importCategoryLabel() {
        return STATE.categoryEditText.isBlank()
                ? Component.translatable("gui.foxmodelloader.model_panel.all_models").getString()
                : STATE.categoryEditText;
    }

    void cycleImportCategory() {
        List<String> options = new ArrayList<>();
        options.add("");
        options.addAll(controller.listCategories());
        int index = options.indexOf(STATE.categoryEditText);
        STATE.categoryEditText = options.get((index + 1) % options.size());
    }

    void createCategoryFromInput() {
        setStatus(controller.createCategory(STATE.categoryEditText));
        rebuildWidgets();
    }

    void moveSelectionToCategory() {
        Collection<String> models = selectedModelIds.isEmpty() && !STATE.selectedModelId.isBlank()
                ? List.of(STATE.selectedModelId) : new HashSet<>(selectedModelIds);
        if (models.isEmpty()) {
            return;
        }
        setStatus(controller.moveModels(models, STATE.categoryEditText));
        selectedModelIds.clear();
        STATE.multiSelectMode = false;
        STATE.selectedModelId = "";
        controller.reloadLocalModels(c -> setStatus(c, ChatFormatting.GRAY));
        rebuildWidgets();
    }

    int countModelsInCategory(String category) {
        if (category == null || category.isBlank()) {
            return controller.availableModelCount();
        }
        String prefix = category.endsWith("/") ? category : category + "/";
        int count = 0;
        for (String modelId : controller.availableModelIds()) {
            if (modelId.startsWith(prefix)) {
                count++;
            }
        }
        return count;
    }

    List<String> selectedModelIds() {
        return new ArrayList<>(selectedModelIds);
    }

    String selectedModelNames() {
        List<String> names = new ArrayList<>();
        for (String modelId : selectedModelIds) {
            ModelAssembly assembly = controller.assemblyOrNull(modelId);
            names.add(displayName(modelId, assembly));
            if (names.size() >= 4) {
                break;
            }
        }
        if (names.isEmpty() && !STATE.selectedModelId.isBlank()) {
            names.add(displayName(STATE.selectedModelId,
                    controller.assemblyOrNull(STATE.selectedModelId)));
        }
        String joined = String.join("、", names);
        if (selectedModelIds.size() > names.size()) {
            joined = joined + "…";
        }
        return joined;
    }

    void openRoulette() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        com.micaftic.morpher.capability.PlayerCapability.get(minecraft.player).ifPresent(cap -> {
            String modelId = cap.getModelId();
            ModelAssembly assembly = cap.getModelAssembly();
            if (assembly != null && !assembly.isGltf() && assembly.getModelData() != null
                    && !assembly.getModelData().getModelProperties().getExtraAnimation().isEmpty()) {
                com.micaftic.morpher.util.InputUtil.setScreen(new com.micaftic.morpher.core.gui.UnifiedRouletteScreen(modelId,
                        assembly, cap));
            }
        });
    }

    /** Opens the per-model configuration panel (board 07) for the model currently applied. */
    void openSelectedModelSettings() {
        var minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        com.micaftic.morpher.capability.PlayerCapability.get(minecraft.player).ifPresent(cap -> {
            ModelAssembly assembly = cap.getModelAssembly();
            if (assembly == null) {
                setStatus(Component.translatable("gui.foxmodelloader.model_panel.select_model"),
                        ChatFormatting.YELLOW);
                return;
            }
            com.micaftic.morpher.util.InputUtil.setScreen(new com.micaftic.morpher.core.gui.ModelSettingsScreen(assembly, cap,
                    this, null));
        });
    }

    void openHudLayout() {
        InputUtil.setScreen(new HudLayoutScreen(this,
                Component.translatable("gui.foxmodelloader.classic_hud_layout.title"),
                com.micaftic.morpher.config.ExtraPlayerRenderConfig.CLASSIC_HUD_LAYOUT,
                HudLayoutScreen.classicPreview()));
    }

    void clearModelCaches() {
        controller.reloadLocalModels(c -> setStatus(c, ChatFormatting.GRAY));
        setStatus(Component.translatable("gui.foxmodelloader.model_panel.setting.clear_cache.done"),
                ChatFormatting.GREEN);
    }

    void dumpPanelState() {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : STATE.devSnapshot().entrySet()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            json.append('"').append(entry.getKey()).append("\":");
            Object value = entry.getValue();
            if (value instanceof Boolean || value instanceof Number) {
                json.append(value);
            } else {
                json.append('"').append(String.valueOf(value).replace("\\", "\\\\")
                        .replace("\"", "\\\"")).append('"');
            }
        }
        json.append('}');
        net.minecraft.client.Minecraft.getInstance().keyboardHandler
                .setClipboard(json.toString());
        setStatus(Component.translatable(
                "gui.foxmodelloader.model_panel.developer.action.dump_state.done"),
                ChatFormatting.GREEN);
    }

    void resetPanelState() {
        STATE_CACHE.clear();
        STATE.modelFilter = ModelPanelState.ModelFilter.ALL;
        STATE.modelSearchText = "";
        STATE.modelScroll = 0;
        STATE.selectedModelId = "";
        STATE.selectedTextureId = "";
        STATE.currentPath = "";
        STATE.multiSelectMode = false;
        STATE.settingGroup = ModelPanelState.SettingGroup.DEVELOPER;
        STATE.settingsScroll = 0;
        selectedModelIds.clear();
        rebuildWidgets();
        setStatus(Component.translatable(
                "gui.foxmodelloader.model_panel.developer.action.reset_state.done"),
                ChatFormatting.GREEN);
    }

    void cyclePickerStyle() {
        ModelPickerLayout.Style next = switch (STATE.pickerStylePinned ? STATE.pickerStyle
                : ModelPickerLayout.Style.AUTO) {
            case AUTO -> ModelPickerLayout.Style.CARDS;
            case CARDS -> ModelPickerLayout.Style.LIST;
            case LIST -> ModelPickerLayout.Style.AUTO;
        };
        STATE.pickerStyle = next;
        STATE.pickerStylePinned = true;
        GeneralConfig.MODEL_PICKER_STYLE.set(GeneralConfig.ModelPickerStyle.valueOf(next.name()));
        GeneralConfig.MODEL_PICKER_STYLE.save();
        STATE.modelScroll = 0;
    }

    ModelPickerLayout.Style pickerStyle() {
        return STATE.pickerStylePinned ? STATE.pickerStyle : ModelPickerLayout.Style.AUTO;
    }

    String pickerStyleLabel() {
        ModelPickerLayout.Style style = STATE.pickerStylePinned ? STATE.pickerStyle
                : ModelPickerLayout.Style.AUTO;
        return Component.translatable("gui.foxmodelloader.model_panel.picker."
                + style.name().toLowerCase(Locale.ROOT)).getString();
    }

    void cycleLoadingPosition() {
        controller.stepLoadingPosition(true);
    }

    // ----------------------------------------------------------------- helpers

    @Override
    protected FoxTab activeTab() {
        return switch (STATE.activeTab) {
            case MODEL -> FoxTab.MODELS;
            case FAKE_PLAYERS -> FoxTab.FAKE_PLAYERS;
            case RESOURCE -> FoxTab.RESOURCE;
            case SETTINGS -> FoxTab.SETTINGS;
        };
    }

    @Override
    protected void openTab(FoxTab tab) {
        switch (tab) {
            case MODELS -> STATE.activeTab = ModelPanelState.Tab.MODEL;
            case FAKE_PLAYERS -> {
                STATE.activeTab = ModelPanelState.Tab.FAKE_PLAYERS;
                FakePlayerListCache.replace(List.of());
                NetworkHandler.sendToServer(new C2SRequestFakePlayerListPacket());
            }
            case RESOURCE -> {
                STATE.activeTab = ModelPanelState.Tab.RESOURCE;
                STATE.resourcePage = ModelPanelState.ResourcePage.BROWSE;
                STATE.resourceLoaded = false;
            }
            case SETTINGS -> STATE.activeTab = ModelPanelState.Tab.SETTINGS;
        }
        rebuildWidgets();
    }

    public void rebuildWidgets() {
        init();
    }

    /** Draws the compact page header used by the import/category pages. */
    void drawPageHeader(GuiGraphicsExtractor g, int mouseX, int mouseY, Component title, Component meta) {
        int x = shell.contentX;
        int y = shell.titleY;
        boolean hover = mouseX >= x - 2 && mouseX < x + 16 && mouseY >= y - 2
                && mouseY < y + 16;
        FoxDraw.icon(g, FoxIcon.ARROW_LEFT, x, y, 14,
                hover ? FoxPalette.ACCENT : FoxPalette.TEXT);
        registerHit(x - 2, y - 2, 18, 18,
                Component.translatable("gui.foxmodelloader.model_panel.back"), this::backFromSecondary);
        FoxDraw.textScaled(g, this.font, title, x + 24, y, 1.5f, FoxPalette.TEXT);
        int titleW = Math.round(this.font.width(title) * 1.5f);
        if (meta != null && !meta.getString().isEmpty()) {
            FoxDraw.text(g, this.font, Component.literal(FoxDraw.ellipsize(this.font,
                            meta.getString(), shell.contentW - titleW - 40)), x + titleW + 36,
                    shell.metaY, FoxPalette.TEXT_SOFT);
        }
    }

    @Override
    public void registerHit(int x, int y, int w, int h, Component tooltip, Runnable action) {
        hit(x, y, w, h, tooltip, action);
    }

    String resourceDetail(ModelRepoEntry entry) {
        List<String> parts = new ArrayList<>();
        parts.add(entry.fileName());
        if (entry.size() > 0) {
            parts.add(controller.formatBytes(entry.size()));
        }
        if (!entry.author().isBlank()) {
            parts.add(entry.author());
        }
        if (!entry.tags().isBlank()) {
            parts.add(entry.tags());
        }
        return String.join(" · ", parts);
    }

    public void setFooterLeft(Component component) {
        this.footerLeft = component;
    }

    void setStatus(Component component) {
        setStatus(component, ChatFormatting.GRAY);
    }

    void setStatus(Component component, ChatFormatting color) {
        this.status = component == null ? Component.empty() : component;
        this.statusColor = color == null ? ChatFormatting.GRAY : color;
    }

    Component status() {
        return status;
    }

    ChatFormatting statusColor() {
        return statusColor;
    }

    String displayName(String modelId, ModelAssembly assembly) {
        if (assembly == null) {
            return lazyModelDisplayName(modelId);
        }
        try {
            String name = assembly.getDisplayName(modelId);
            return name == null || name.isBlank() ? modelId : name;
        } catch (Exception ignored) {
            return modelId;
        }
    }

    String lazyModelDisplayName(String modelId) {
        String sniffed = controller.lazyModelDisplayName(modelId);
        return sniffed == null || sniffed.isBlank() ? modelId : sniffed;
    }

    String modelSubtitle(String modelId, ModelAssembly assembly) {
        List<String> parts = new ArrayList<>();
        if (controller.isLocalOnlyModel(modelId)) {
            parts.add("local");
        }
        if (assembly.getTextureRegistry().isAuthModel()) {
            parts.add("auth");
        }
        if (assembly.isRuntimeResident()) {
            parts.add(assembly.getTextureNames().size() + " tex");
        }
        return String.join(" · ", parts);
    }

    private String authors(Metadata metadata) {
        if (metadata == null || metadata.getAuthors() == null || metadata.getAuthors().isEmpty()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (AuthorInfo author : metadata.getAuthors()) {
            if (author != null && author.getName() != null && !author.getName().isBlank()) {
                names.add(author.getName());
            }
        }
        return String.join(", ", names);
    }

    ModelAssembly selectedAssembly() {
        if (STATE.selectedModelId.isBlank()) {
            return null;
        }
        return controller.assemblyOrNull(STATE.selectedModelId);
    }

    String selectedTextureOrDefault(ModelAssembly assembly) {
        if (assembly == null) {
            return STATE.selectedTextureId;
        }
        List<String> textures = assembly.getTextureNames();
        if (textures.isEmpty()) {
            return "default";
        }
        if (STATE.selectedTextureId != null && textures.contains(STATE.selectedTextureId)) {
            return STATE.selectedTextureId;
        }
        return textures.get(0);
    }

    private Set<String> authModels() {
        try {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player == null) {
                return Set.of();
            }
            return com.micaftic.morpher.capability.AuthModelsCapability.get(player)
                    .map(com.micaftic.morpher.capability.AuthModelsCapability::getAuthModels)
                    .orElse(Set.of());
        } catch (Throwable ignored) {
            return Set.of();
        }
    }

    private Set<String> starModels() {
        try {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player == null) {
                return Set.of();
            }
            return com.micaftic.morpher.capability.StarModelsCapability.get(player)
                    .map(com.micaftic.morpher.capability.StarModelsCapability::getStarModels)
                    .orElse(Set.of());
        } catch (Throwable ignored) {
            return Set.of();
        }
    }

    // -------------------------------------------------------- grid host hooks

    @Override
    public net.minecraft.client.gui.Font font() {
        return this.font;
    }

    private void warmLocalCards(List<ModelEntry> entries, int start, int count) {
        long now = System.currentTimeMillis();
        if (now - this.lastWarmLocalCardMillis < 250L || controller.isAnyLocalModelLoadInFlight()) {
            return;
        }
        int end = Math.min(entries.size(), start + Math.max(0, count));
        for (int i = start; i < end; i++) {
            ModelEntry entry = entries.get(i);
            if (entry.folder() || entry.locked() || "default".equals(entry.modelId())) {
                continue;
            }
            if (controller.residentAssemblyOrNull(entry.modelId()) == null
                    && controller.canAttemptWarmup(entry.modelId())) {
                this.lastWarmLocalCardMillis = now;
                controller.requestWarmupModelLoad(entry.modelId());
                return;
            }
        }
    }

    @Override
    public ModelAssembly assemblyOrNull(String modelId) {
        return controller.assemblyOrNull(modelId);
    }

    @Override
    public ModelAssembly residentAssemblyOrNull(String modelId) {
        return controller.residentAssemblyOrNull(modelId);
    }

    @Override
    public void requestLazyLoad(String modelId, boolean hovered) {
        if (hovered) {
            controller.requestHoverModelLoad(modelId);
        } else {
            controller.requestWarmupModelLoad(modelId);
        }
    }

    @Override
    public void markModelUsed(String modelId) {
        controller.markModelUsed(modelId);
    }

    @Override
    public String textureFor(ModelAssembly assembly) {
        return selectedTextureOrDefault(assembly);
    }

    @Override
    public String cardTextureFor(String modelId, ModelAssembly assembly) {
        if (isSelected(modelId)) {
            return selectedTextureOrDefault(assembly);
        }
        if (assembly == null) {
            return "default";
        }
        List<String> textures = assembly.getTextureNames();
        if (textures.isEmpty()) {
            return "default";
        }
        if (textures.contains("default")) {
            return "default";
        }
        return textures.get(0);
    }

    @Override
    public Identifier textureLocation(TextureHandle texture, int fallbackWidth) {
        return controller.textureLocation(texture, fallbackWidth);
    }

    @Override
    public boolean isSelected(String modelId) {
        return modelId.equals(STATE.selectedModelId);
    }

    @Override
    public boolean isMultiSelected(String modelId) {
        return selectedModelIds.contains(modelId);
    }

    @Override
    public boolean isStarred(String modelId) {
        return starModels().contains(modelId);
    }

    @Override
    public boolean isMultiSelectMode() {
        return STATE.multiSelectMode;
    }
}
