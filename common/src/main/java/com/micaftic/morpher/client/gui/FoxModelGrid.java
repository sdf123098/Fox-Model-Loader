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
import com.micaftic.morpher.client.renderer.preview.GuiModelRenderer;
import com.micaftic.morpher.client.entity.PlayerPreviewEntity;
import com.micaftic.morpher.client.texture.OuterFileTexture;
import com.micaftic.morpher.client.ClientModelManager;
import com.micaftic.morpher.client.gui.metadata.ModelDisplayAssets;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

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

    interface Host {
        Font font();

        void registerHit(int x, int y, int w, int h, Component tooltip, Runnable action);

        ModelAssembly assemblyOrNull(String modelId);

        void markModelUsed(String modelId);

        String textureFor(ModelAssembly assembly);

        Identifier textureLocation(AbstractTexture texture, int fallbackWidth);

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
    }

    /**
     * Draws one page of cards and registers their hit areas.
     *
     * @return the resolved layout, so the caller can render the pager from the same numbers
     */
    ModelPickerLayout.Cards render(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, int h,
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
        for (int i = 0; i < cards.capacity() && start + i < entries.size(); i++) {
            int cx = x0 + (i % cards.cols()) * (cards.cellW() + ModelPickerLayout.CARD_GAP);
            int cy = y0 + (i / cards.cols()) * (cards.cellH() + ModelPickerLayout.CARD_GAP);
            drawCard(g, entries.get(start + i), i, cx, cy, cards.cellW(), cards.cellH(),
                    start + i == hoverIndex);
        }
        return cards;
    }

    private void drawEmpty(GuiGraphicsExtractor g, int x, int y, int w, int h) {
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

    private void drawCard(GuiGraphicsExtractor g, ModelEntry entry, int slot, int cx, int cy, int cw, int ch,
                          boolean hover) {
        boolean folder = entry.folder();
        boolean selected = !folder && host.isSelected(entry.modelId());
        boolean multi = !folder && !selected && host.isMultiSelected(entry.modelId());
        boolean starred = !folder && host.isStarred(entry.modelId());
        int nameH = ModelPickerLayout.nameBandH(ch);
        int coverH = Math.max(1, ch - nameH);

        int base = selected ? FoxPalette.SURFACE_4 : hover ? FoxPalette.SURFACE_3 : FoxPalette.SURFACE_2;
        FoxDraw.fill(g, cx, cy, cw, ch, base);

        if (folder) {
            FoxDraw.fill(g, cx + 1, cy + 1, cw - 2, coverH - 1, FoxPalette.SURFACE_3);
            drawFolderCover(g, entry, cx + 4, cy + 4, cw - 8, coverH - 8);
        } else if (entry.locked()) {
            FoxDraw.iconCentered(g, FoxIcon.LOCK, cx, cy, cw, coverH, 18, FoxPalette.TEXT_FAINT);
        } else {
            drawModelCover(g, slot, entry.modelId(), cx, cy, cw, ch, coverH);
        }

        FoxDraw.captionBand(g, host.font(), Component.literal(entry.title()), cx, cy + coverH, cw,
                nameH, selected);

        if (!folder) {
            if (multi || (host.isMultiSelectMode() && (selected || multi))) {
                FoxDraw.checkDot(g, cx + cw - 16, cy + 4, true, true);
            } else if (selected) {
                FoxDraw.checkDot(g, cx + cw - 16, cy + 4, true, false);
            } else if (starred) {
                FoxDraw.icon(g, FoxIcon.STAR, cx + cw - 15, cy + 4, 11, FoxPalette.ACCENT);
            }
            if (entry.locked()) {
                FoxDraw.fill(g, cx, cy, cw, ch, 0x9F000000);
            }
            FoxDraw.outline(g, cx, cy, cw, ch, selected ? FoxPalette.ACCENT
                    : hover ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        } else {
            FoxDraw.outline(g, cx, cy, cw, ch, hover ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        }

        host.registerHit(cx, cy, cw, ch, Component.literal(entry.title()),
                () -> host.clickEntry(entry));
    }

    private void drawFolderCover(GuiGraphicsExtractor g, ModelEntry entry, int x, int y, int w, int h) {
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

    private void drawModelCover(GuiGraphicsExtractor g, int slot, String modelId, int cx, int cy, int cw,
                                int ch, int coverH) {
        ModelAssembly assembly = host.assemblyOrNull(modelId);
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

    private boolean drawFigure(GuiGraphicsExtractor g, int slot, String modelId, ModelAssembly assembly,
                               int cx, int cy, int cw, int coverH) {
        try {
            String textureId = host.textureFor(assembly);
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
            GuiModelRenderer.enqueueLivingPreview(g, left, top, right, bottom,
                    cx + cw / 2.0f, cy + coverH - 3.0f, scale, 0.0f, entity,
                    RendererManager.getPlayerRenderer(), disableRotation, true, yaw, 0.0f, false,
                    GuiModelRenderer.DollOptions.GUI_PREVIEW);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void drawLoading(GuiGraphicsExtractor g, int cx, int cy, int cw, int coverH) {
        String dots = "…";
        FoxDraw.textCentered(g, host.font(), Component.literal(dots), cx + cw / 2,
                cy + Math.max(4, (coverH - 8) / 2), FoxPalette.TEXT_FAINT);
    }

    /** Fits cover art into the rect without stretching; returns false when no usable texture. */
    private boolean drawCoverImage(GuiGraphicsExtractor g, AbstractTexture texture, int x, int y, int w,
                                   int h) {
        if (texture == null || w <= 0 || h <= 0) {
            return false;
        }
        int[] dims = coverDimensions(texture);
        if (dims == null) {
            return false;
        }
        Identifier location = host.textureLocation(texture, dims[0]);
        if (location == null) {
            return false;
        }
        int texW = dims[0];
        int texH = dims[1];
        double fit = Math.min((double) w / texW, (double) h / texH);
        int dw = Math.max(1, (int) Math.floor(texW * fit));
        int dh = Math.max(1, (int) Math.floor(texH * fit));
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;
        g.blit(location, dx, dy, dx + dw, dy + dh, 0.0f, 1.0f, 0.0f, 1.0f);
        return true;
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
        int cols = Math.max(1, w / 240);
        int rows = Math.max(1, (h - 8) / LIST_ROW);
        return cols * rows;
    }

    static final int LIST_ROW = 24;

    /** Classic list view (Model picker style "LIST"). */
    void renderList(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, int h,
                    List<ModelEntry> entries, int page) {
        if (entries.isEmpty()) {
            drawEmpty(g, x, y, w, h);
            return;
        }
        int cols = Math.max(1, w / 240);
        int rows = Math.max(1, (h - 8) / LIST_ROW);
        int capacity = cols * rows;
        int start = Math.max(0, page) * capacity;
        int colW = w / cols;
        for (int i = 0; i < capacity && start + i < entries.size(); i++) {
            ModelEntry entry = entries.get(start + i);
            int cx = x + (i % cols) * colW;
            int cy = y + 4 + (i / cols) * LIST_ROW;
            boolean selected = !entry.folder() && host.isSelected(entry.modelId());
            boolean hover = mouseX >= cx && mouseX < cx + colW - 4 && mouseY >= cy
                    && mouseY < cy + LIST_ROW - 2;
            FoxDraw.fill(g, cx, cy, colW - 4, LIST_ROW - 2,
                    selected ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.HOVER
                            : ((i & 1) == 0 ? FoxPalette.SURFACE_1 : 0x00000000));
            if (selected) {
                FoxDraw.fill(g, cx, cy, 2, LIST_ROW - 2, FoxPalette.ACCENT);
            }
            FoxDraw.icon(g, entry.folder() ? FoxIcon.FOLDER
                    : entry.locked() ? FoxIcon.LOCK : FoxIcon.BOX, cx + 7, cy + 5, 12,
                    selected ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
            FoxDraw.text(g, host.font(), Component.literal(FoxDraw.ellipsize(host.font(),
                            entry.title(), colW - 54)), cx + 24, cy + 7,
                    selected ? FoxPalette.TEXT : FoxPalette.TEXT_SOFT);
            host.registerHit(cx, cy, colW - 4, LIST_ROW - 2, Component.literal(entry.title()),
                    () -> host.clickEntry(entry));
        }
    }
}
