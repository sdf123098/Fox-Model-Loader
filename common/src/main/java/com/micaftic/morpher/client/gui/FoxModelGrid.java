package com.micaftic.morpher.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.model.ModelAssembly;
import com.micaftic.morpher.client.renderer.RendererManager;
import com.micaftic.morpher.client.renderer.ModelPreviewRenderer;
import com.micaftic.morpher.client.entity.PlayerPreviewEntity;
import com.micaftic.morpher.client.texture.OuterFileTexture;
import com.micaftic.morpher.client.ClientModelManager;
import com.micaftic.morpher.client.gui.metadata.ModelDisplayAssets;
import com.micaftic.morpher.config.GeneralConfig;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Model browser grid for the Fox interface.
 *
 * <p>Cards follow the board description: a live 3D figure (or the model's own card art when the
 * pack ships {@code gui_background}/{@code gui_foreground}) above a fixed caption band, with the
 * accent outline for the applied model and a check mark for multi-selection.</p>
 */
final class FoxModelGrid {
    /** Pixel size cache for cover art, keyed weakly so released textures drop out. */
    private static final Map<AbstractTexture, int[]> COVER_DIMENSIONS = new WeakHashMap<>();

    /**
     * 每个模型是否自带卡面素材（{@code gui_background} / {@code gui_foreground}）的记忆表。
     *
     * <p>模型装配是懒加载的：面板刚打开、或缓存被清掉时 {@code assemblyOrNull} 会短暂返回 null。
     * 如果这时按“没有素材”处理，卡片会退回“封面 + 名字条”布局，整卡素材被名字条截断，
     * 看起来就是卡面没贴着卡片。这里把观察到的结果记住，装配暂时不在也不改变布局。</p>
     */
    private static final Map<String, Boolean> CARD_ART = new java.util.concurrent.ConcurrentHashMap<>();

    /** 卡片是否自带卡面素材（{@code gui_background} 或 {@code gui_foreground}）。 */
    private boolean hasOwnCardArt(String modelId) {
        if (!nativeCardArtEnabled()) {
            return false;
        }
        ModelAssembly assembly = host.residentAssemblyOrNull(modelId);
        if (assembly != null) {
            ModelDisplayAssets assets = assembly.getTextureRegistry();
            boolean has = assets != null
                    && (assets.getGuiBackground() != null || assets.getGuiForeground() != null);
            CARD_ART.put(modelId, has);
            return has;
        }
        return CARD_ART.getOrDefault(modelId, false);
    }

    interface Host {
        Font font();

        void registerHit(int x, int y, int w, int h, Component tooltip, Runnable action);

        ModelAssembly assemblyOrNull(String modelId);

        default ModelAssembly residentAssemblyOrNull(String modelId) {
            return assemblyOrNull(modelId);
        }

        default void requestLazyLoad(String modelId, boolean hovered) {
            assemblyOrNull(modelId);
        }

        void markModelUsed(String modelId);

        String textureFor(ModelAssembly assembly);

        default String cardTextureFor(String modelId, ModelAssembly assembly) {
            return textureFor(assembly);
        }

        ResourceLocation textureLocation(AbstractTexture texture, int fallbackWidth);

        boolean isSelected(String modelId);

        boolean isMultiSelected(String modelId);

        boolean isStarred(String modelId);

        boolean isMultiSelectMode();

        void clickEntry(ModelEntry entry);
    }

    private final Host host;
    private final List<PlayerPreviewEntity> pool = new ArrayList<>();
    private final List<String> poolModels = new ArrayList<>();
    private final List<String> poolTextures = new ArrayList<>();
    private final LazyCardHoverGate hoverGate = new LazyCardHoverGate();

    FoxModelGrid(Host host) {
        this.host = host;
    }

    /** Releases model references held by the preview pool (called when the screen closes). */
    void dispose() {
        for (PlayerPreviewEntity entity : pool) {
            try {
                entity.resetModel();
            } catch (Exception ignored) {
            }
        }
        pool.clear();
        poolModels.clear();
        poolTextures.clear();
        hoverGate.reset();
    }

    /**
     * Draws one page of cards and registers their hit areas.
     *
     * @return the resolved layout, so the caller can render the pager from the same numbers
     */
    ModelPickerLayout.Cards render(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, int h,
                                   List<ModelEntry> entries, int page) {
        ModelPickerLayout.Cards cards = ModelPickerLayout.cards(w, h);
        if (entries.isEmpty()) {
            drawEmpty(g, x, y, w, h);
            return cards;
        }
        int start = Math.max(0, page) * cards.capacity();
        int x0 = x + cards.originX(w);
        int y0 = y + cards.originY(h);
        ensurePool(cards.capacity());
        int hoverIndex = -1;
        for (int i = 0; i < cards.capacity() && start + i < entries.size(); i++) {
            int cx = x0 + (i % cards.cols()) * (cards.cellW() + ModelPickerLayout.CARD_GAP);
            int cy = y0 + (i / cards.cols()) * (cards.cellH() + ModelPickerLayout.CARD_GAP);
            if (mouseX >= cx && mouseX < cx + cards.cellW() && mouseY >= cy
                    && mouseY < cy + cards.cellH()) {
                hoverIndex = start + i;
                break;
            }
        }
        if (hoverIndex >= 0 && hoverIndex < entries.size()) {
            ModelEntry hovered = entries.get(hoverIndex);
            if (!hovered.folder() && !hovered.locked()
                    && host.residentAssemblyOrNull(hovered.modelId()) == null
                    && this.hoverGate.shouldTriggerLoad(hovered.modelId(), System.currentTimeMillis())) {
                host.requestLazyLoad(hovered.modelId(), true);
            }
        } else {
            this.hoverGate.reset();
        }
        for (int i = 0; i < cards.capacity() && start + i < entries.size(); i++) {
            int cx = x0 + (i % cards.cols()) * (cards.cellW() + ModelPickerLayout.CARD_GAP);
            int cy = y0 + (i / cards.cols()) * (cards.cellH() + ModelPickerLayout.CARD_GAP);
            drawCard(g, entries.get(start + i), i, cx, cy, cards.cellW(), cards.cellH(),
                    start + i == hoverIndex);
        }
        return cards;
    }

    private void drawEmpty(GuiGraphics g, int x, int y, int w, int h) {
        FoxDraw.iconCentered(g, FoxIcon.BOX, x, y + h / 2 - 26, w, 20, 20, FoxPalette.SURFACE_5);
        FoxDraw.textCentered(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.no_models"), x + w / 2,
                y + h / 2 + 2, FoxPalette.TEXT_SOFT);
    }

    private void ensurePool(int size) {
        while (pool.size() < size) {
            pool.add(new PlayerPreviewEntity());
            poolModels.add("");
            poolTextures.add("");
        }
    }

    private PlayerPreviewEntity previewEntity(int slot, String modelId, String textureId,
                                              ModelAssembly assembly) {
        if (slot < 0 || slot >= pool.size()) {
            return null;
        }
        PlayerPreviewEntity entity = pool.get(slot);
        if (!modelId.equals(poolModels.get(slot)) || !Objects.equals(textureId, poolTextures.get(slot))
                || entity.getModelAssembly() != assembly || !entity.isModelReady()) {
            try {
                entity.initModelWithTexture(modelId, textureId);
            } catch (Exception exception) {
                return null;
            }
            poolModels.set(slot, modelId);
            poolTextures.set(slot, textureId);
        }
        return entity;
    }

    private void drawCard(GuiGraphics g, ModelEntry entry, int slot, int cx, int cy, int cw, int ch,
                          boolean hover) {
        boolean folder = entry.folder();
        boolean selected = !folder && host.isSelected(entry.modelId());
        boolean multi = !folder && !selected && host.isMultiSelected(entry.modelId());
        boolean starred = !folder && host.isStarred(entry.modelId());
        // 自带卡面素材（gui_background / gui_foreground）的模型：素材本身就是一整张卡，
        // 再切一条名字条出来会让背景和卡片对不齐，所以名字直接压在素材底部。
        boolean ownArt = !folder && !entry.locked() && hasOwnCardArt(entry.modelId());
        int nameH = ownArt ? 0 : ModelPickerLayout.nameBandH(ch);
        int coverH = Math.max(1, ch - nameH);

        int base = selected ? FoxPalette.SURFACE_4 : hover ? FoxPalette.SURFACE_3 : FoxPalette.SURFACE_2;
        int radius = FoxDraw.RADIUS_CARD;
        FoxDraw.roundFill(g, cx, cy, cw, ch, radius, base);

        if (folder) {
            drawFolderCover(g, entry, cx, cy, cw, ch);
        } else if (entry.locked()) {
            FoxDraw.roundFill(g, cx, cy, cw, ch, radius, FoxPalette.SURFACE_3);
            FoxDraw.iconCentered(g, FoxIcon.LOCK, cx, cy, cw, ch, 18, FoxPalette.TEXT_FAINT);
        } else {
            drawModelCover(g, slot, entry.modelId(), cx, cy, cw, ch, coverH);
        }

        if (ownArt) {
            FoxDraw.overlayLabel(g, host.font(), Component.literal(entry.title()), cx, cy, cw, ch,
                    selected);
        } else {
            FoxDraw.captionBand(g, host.font(), Component.literal(entry.title()), cx, cy + coverH, cw,
                    nameH, selected);
        }

        // 卡面素材是直接 blit 进来的矩形，这里把四角按卡片圆角盖回背景色，卡片看起来才是圆角。
        FoxDraw.roundCornerMask(g, cx, cy, cw, ch, radius, 0xF0171717);

        if (!folder) {
            if (multi || (host.isMultiSelectMode() && (selected || multi))) {
                FoxDraw.checkDot(g, cx + cw - 16, cy + 4, true, true);
            } else if (selected) {
                FoxDraw.checkDot(g, cx + cw - 16, cy + 4, true, false);
            } else if (starred) {
                FoxDraw.icon(g, FoxIcon.STAR, cx + cw - 15, cy + 4, 11, FoxPalette.ACCENT);
            }
            if (entry.locked()) {
                FoxDraw.roundFill(g, cx, cy, cw, ch, radius, 0x9F000000);
            }
            FoxDraw.roundOutline(g, cx, cy, cw, ch, radius, selected ? FoxPalette.ACCENT
                    : hover ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        } else {
            FoxDraw.roundOutline(g, cx, cy, cw, ch, radius,
                    hover ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        }

        host.registerHit(cx, cy, cw, ch, Component.literal(entry.title()),
                () -> host.clickEntry(entry));
    }

    private void drawFolderCover(GuiGraphics g, ModelEntry entry, int x, int y, int w, int h) {
        AbstractTexture texture = null;
        try {
            var pack = ClientModelManager.getModelPackMap().get(entry.modelId());
            texture = pack == null ? null : pack.getTexture();
        } catch (Exception ignored) {
        }
        if (!drawCoverImage(g, texture, x, y, w, h)) {
            FoxDraw.iconCentered(g, FoxIcon.FOLDER, x, y, w, h, Math.min(28, Math.min(w, h) - 2),
                    FoxPalette.TEXT_FAINT);
        }
    }

    private void drawModelCover(GuiGraphics g, int slot, String modelId, int cx, int cy, int cw,
                                int ch, int coverH) {
        ModelAssembly assembly = host.residentAssemblyOrNull(modelId);
        if (assembly == null) {
            drawLoading(g, cx, cy, cw, coverH);
            return;
        }
        ModelDisplayAssets assets = assembly.getTextureRegistry();
        AbstractTexture background = assets == null ? null : assets.getGuiBackground();
        AbstractTexture foreground = assets == null ? null : assets.getGuiForeground();
        boolean hasBackground = drawCoverImage(g, background, cx, cy, cw, ch);
        if (!hasBackground) {
            drawCoverImage(g, foreground, cx, cy, cw, ch);
        }
        boolean drewFigure = false;
        if (!assembly.isGltf() && cw >= 18 && coverH >= 26) {
            drewFigure = drawFigure(g, slot, modelId, assembly, cx, cy, cw, coverH);
        }
        if (foreground != null && foreground != background) {
            drawCoverImage(g, foreground, cx, cy, cw, ch);
        }
        if (!drewFigure && !hasBackground && foreground == null) {
            FoxDraw.iconCentered(g, FoxIcon.BOX, cx, cy, cw, coverH,
                    Math.min(30, Math.min(cw, coverH) - 8), FoxPalette.TEXT_FAINT);
        }
    }

    private boolean drawFigure(GuiGraphics g, int slot, String modelId, ModelAssembly assembly,
                               int cx, int cy, int cw, int coverH) {
        try {
            String textureId = host.cardTextureFor(modelId, assembly);
            PlayerPreviewEntity entity = previewEntity(slot, modelId, textureId, assembly);
            if (entity == null) {
                return false;
            }
            host.markModelUsed(modelId);
            if (!entity.isModelReady()) {
                return false;
            }
            boolean disableRotation;
            try {
                var properties = assembly.getModelData().getModelProperties();
                disableRotation = properties != null && properties.isDisablePreviewRotation();
            } catch (Exception ignored) {
                disableRotation = false;
            }
            float scale = ModelPickerLayout.figureScale(coverH);
            float yaw = disableRotation ? 180.0f : 176.0f;
            int left = cx + 1;
            int top = cy + 1;
            int right = cx + cw - 1;
            int bottom = cy + coverH - 1;
            ModelPreviewRenderer.renderLivingEntityPreview(g, left, top, right, bottom,
                    cx + cw / 2.0f, cy + coverH - 3.0f, scale, 0.0f,
                    entity, RendererManager.getPlayerRenderer(), disableRotation, true, yaw);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void drawLoading(GuiGraphics g, int cx, int cy, int cw, int coverH) {
        String dots = "…";
        FoxDraw.textCentered(g, host.font(), Component.literal(dots), cx + cw / 2,
                cy + Math.max(4, (coverH - 8) / 2), FoxPalette.TEXT_FAINT);
    }

    /** Fits cover art into the rect without stretching; returns false when no usable texture. */
    private boolean drawCoverImage(GuiGraphics g, AbstractTexture texture, int x, int y, int w,
                                   int h) {
        if (texture == null || w <= 0 || h <= 0) {
            return false;
        }
        int[] dims = coverDimensions(texture);
        if (dims == null) {
            return false;
        }
        ResourceLocation location = host.textureLocation(texture, dims[0]);
        if (location == null) {
            return false;
        }
        int texW = dims[0];
        int texH = dims[1];
        // 铺满整张卡（object-fit: cover）：保持素材自身比例，超出的那一侧裁掉，
        // 四边不留底色、也不做非等比拉伸。
        double artRatio = (double) texW / (double) texH;
        double cellRatio = (double) w / (double) h;
        int srcX = 0;
        int srcY = 0;
        int srcW = texW;
        int srcH = texH;
        if (artRatio > cellRatio) {
            srcW = Math.max(1, (int) Math.round(texH * cellRatio));
            srcX = (texW - srcW) / 2;
        } else if (artRatio < cellRatio) {
            srcH = Math.max(1, (int) Math.round(texW / cellRatio));
            srcY = (texH - srcH) / 2;
        }
        g.blit(location, x, y, w, h, srcX, srcY, srcW, srcH, texW, texH);
        return true;
    }

    /** 设置里的「显示原生动画卡片」开关；配置未就绪时按开启处理。 */
    private static boolean nativeCardArtEnabled() {
        try {
            return GeneralConfig.SHOW_NATIVE_MODEL_CARD == null || GeneralConfig.SHOW_NATIVE_MODEL_CARD.get();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static int[] coverDimensions(AbstractTexture texture) {
        if (!(texture instanceof OuterFileTexture outer)) {
            return null;
        }
        synchronized (COVER_DIMENSIONS) {
            int[] dims = COVER_DIMENSIONS.get(texture);
            if (dims == null) {
                dims = pngHeaderSize(outer.getResourceData());
                if (dims != null) {
                    COVER_DIMENSIONS.put(texture, dims);
                }
            }
            return dims;
        }
    }

    private static int[] pngHeaderSize(byte[] data) {
        if (data == null || data.length < 24) {
            return null;
        }
        if ((data[0] & 0xFF) != 0x89 || data[1] != 0x50 || data[2] != 0x4E || data[3] != 0x47) {
            return null;
        }
        int w = readIntBE(data, 16);
        int h = readIntBE(data, 20);
        return w > 0 && h > 0 && w <= 16384 && h <= 16384 ? new int[]{w, h} : null;
    }

    private static int readIntBE(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24) | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8) | (data[offset + 3] & 0xFF);
    }

    /** Rows-per-page for the classic list preference. */
    static int listCapacity(int w, int h) {
        return Math.max(1, (h - 8) / LIST_ROW);
    }

    static final int LIST_ROW = 24;

    /** Classic list view (Model picker style "LIST"): 单列通栏、圆角行。 */
    void renderList(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, int h,
                    List<ModelEntry> entries, int page) {
        if (entries.isEmpty()) {
            drawEmpty(g, x, y, w, h);
            return;
        }
        int rows = Math.max(1, (h - 8) / LIST_ROW);
        int capacity = rows;
        int start = Math.max(0, page) * capacity;
        int rowW = Math.max(1, w - 2);
        for (int i = 0; i < capacity && start + i < entries.size(); i++) {
            ModelEntry entry = entries.get(start + i);
            int cx = x;
            int cy = y + 4 + i * LIST_ROW;
            boolean selected = !entry.folder() && host.isSelected(entry.modelId());
            boolean hover = mouseX >= cx && mouseX < cx + rowW && mouseY >= cy
                    && mouseY < cy + LIST_ROW - 2;
            int fill = selected ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.HOVER
                    : ((i & 1) == 0 ? 0x14F4F4F4 : 0x08F4F4F4);
            FoxDraw.surface(g, cx, cy, rowW, LIST_ROW - 3, FoxDraw.RADIUS_CONTROL, fill,
                    selected ? FoxPalette.ACCENT_LINE : 0);
            if (selected) {
                FoxDraw.roundFill(g, cx + 1, cy + 3, 2, LIST_ROW - 9, 2, FoxPalette.ACCENT);
            }
            FoxDraw.icon(g, entry.folder() ? FoxIcon.FOLDER
                    : entry.locked() ? FoxIcon.LOCK : FoxIcon.BOX, cx + 9, cy + 5, 12,
                    selected ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
            FoxDraw.text(g, host.font(), Component.literal(FoxDraw.ellipsize(host.font(),
                            entry.title(), rowW - 40)), cx + 27, cy + 7,
                    selected ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
            host.registerHit(cx, cy, rowW, LIST_ROW - 3, Component.literal(entry.title()),
                    () -> host.clickEntry(entry));
        }
    }
}
