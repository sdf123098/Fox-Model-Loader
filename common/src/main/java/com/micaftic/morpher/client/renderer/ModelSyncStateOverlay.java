package com.micaftic.morpher.client.renderer;

import com.micaftic.morpher.client.ClientModelManager;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.config.LoadingStateConfig;
import com.micaftic.morpher.core.api.client.HudOverlay;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Sync / model-loading popup aligned with the 26.x Fox UI style:
 * rounded glass surface, {@link FoxPalette} colors, rounded status icon tile, and rounded progress track.
 */
public class ModelSyncStateOverlay implements HudOverlay {
    private static final int WIDTH = 190;
    private static final int HEIGHT = 42;
    private static final int RADIUS = 7;
    private static final int TRACK = 0x33F4F4F4;
    private static final int TEXT = FoxPalette.TEXT;
    private static final int MUTED = FoxPalette.TEXT_SOFT;

    @Override
    public void render(GuiGraphics g, Font font, float partialTick, int screenWidth, int screenHeight) {
        ClientModelManager.tickSyncWatchdog();
        if (LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN.get().booleanValue()) {
            return;
        }
        PopupState state = resolveState();
        if (state == null) {
            return;
        }
        int x = anchorX(screenWidth) + safeInt(LoadingStateConfig.LOADING_STATE_OFFSET_X.get(), 0);
        int y = anchorY(screenHeight) + safeInt(LoadingStateConfig.LOADING_STATE_OFFSET_Y.get(), 0);
        x = Math.max(4, Math.min(screenWidth - WIDTH - 4, x));
        y = Math.max(4, Math.min(screenHeight - HEIGHT - 4, y));

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 200.0f);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            FoxDraw.surface(g, x, y, WIDTH, HEIGHT, RADIUS, FoxPalette.FRAME_DENSE, 0x24FFFFFF);
            drawStatusIcon(g, x + 10, y + 9, state.color(), state.kind());
            g.drawString(font, state.title(), x + 32, y + 6, TEXT, false);
            Component detail = trim(font, state.detail(), WIDTH - 42);
            g.drawString(font, detail, x + 32, y + 19, MUTED, false);
            drawProgress(g, x + 10, y + 33, WIDTH - 20, 4, state.progress(), state.color());
            g.flush();
        } finally {
            g.pose().popPose();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    private static PopupState resolveState() {
        ClientModelManager.SyncStatus syncStatus = ClientModelManager.getSyncStatus();
        int pending = ClientModelManager.getPendingModelCount();
        long terminalSince = syncStatus.getTerminalSinceMillis();
        if (terminalSince > 0L) {
            int seconds = safeInt(LoadingStateConfig.LOADING_STATE_AUTO_HIDE_SECONDS.get(), 4);
            if (System.currentTimeMillis() - terminalSince > seconds * 1000L) {
                return null;
            }
            if (syncStatus.getMessage() != null) {
                return new PopupState(Kind.FAILURE,
                        Component.translatable("gui.foxmodelloader.sync_hint.failed"),
                        syncStatus.getMessage(),
                        FoxPalette.DANGER,
                        1.0f);
            }
            int total = Math.max(0, syncStatus.getTotalModels());
            return new PopupState(Kind.SUCCESS,
                    Component.translatable("gui.foxmodelloader.sync_hint.success"),
                    Component.translatable("gui.foxmodelloader.sync_hint.completed_models", total),
                    FoxPalette.ACCENT,
                    1.0f);
        }
        if (pending > 0) {
            int total = syncStatus.getTotalModels();
            int synced = Math.max(0, syncStatus.getSyncedModels());
            if (total > 0) {
                return new PopupState(Kind.ACTIVE,
                        Component.translatable("gui.foxmodelloader.sync_hint.syncing"),
                        Component.translatable("gui.foxmodelloader.sync_hint.syncing_models", synced, total),
                        FoxPalette.ACCENT,
                        Math.max(0.0f, Math.min(1.0f, (float) synced / total)));
            }
            return new PopupState(Kind.ACTIVE,
                    Component.translatable("gui.foxmodelloader.sync_hint.loading"),
                    Component.translatable("gui.foxmodelloader.sync_hint.loading_detail"),
                    FoxPalette.ACCENT,
                    0.18f);
        }
        return switch (syncStatus.getCurrentState()) {
            case WAITING -> new PopupState(Kind.ACTIVE,
                    Component.translatable("gui.foxmodelloader.sync_hint.waiting"),
                    Component.translatable("gui.foxmodelloader.sync_hint.waiting_detail"),
                    FoxPalette.ACCENT,
                    0.0f);
            case LOADING -> new PopupState(Kind.ACTIVE,
                    Component.translatable("gui.foxmodelloader.sync_hint.loading"),
                    Component.translatable("gui.foxmodelloader.sync_hint.loading_detail"),
                    FoxPalette.ACCENT,
                    0.18f);
            case PREPARING -> new PopupState(Kind.ACTIVE,
                    Component.translatable("gui.foxmodelloader.sync_hint.preparing"),
                    Component.translatable("gui.foxmodelloader.sync_hint.preparing_detail"),
                    FoxPalette.ACCENT,
                    0.34f);
            case SYNCING -> {
                int total = Math.max(1, Math.max(syncStatus.getTotalModels(), syncStatus.getSyncedModels()));
                int synced = Math.max(0, syncStatus.getSyncedModels());
                yield new PopupState(Kind.ACTIVE,
                        Component.translatable("gui.foxmodelloader.sync_hint.syncing"),
                        Component.translatable("gui.foxmodelloader.sync_hint.syncing_models", synced, total),
                        FoxPalette.ACCENT,
                        Math.max(0.0f, Math.min(1.0f, (float) synced / total)));
            }
            case IDLE -> null;
        };
    }

    private static int anchorX(int screenWidth) {
        return switch (LoadingStateConfig.LOADING_STATE_POSITION.get()) {
            case TOP_LEFT, BOTTOM_LEFT -> 10;
            case TOP_CENTER, BOTTOM_CENTER -> (screenWidth - WIDTH) / 2;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - WIDTH - 10;
        };
    }

    private static int anchorY(int screenHeight) {
        return switch (LoadingStateConfig.LOADING_STATE_POSITION.get()) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> 10;
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> screenHeight - HEIGHT - 10;
        };
    }

    private static Component trim(Font font, Component component, int maxWidth) {
        String text = component.getString();
        if (font.width(text) <= maxWidth) {
            return component;
        }
        String ellipsis = "...";
        int keep = text.length();
        while (keep > 0 && font.width(text.substring(0, keep) + ellipsis) > maxWidth) {
            keep--;
        }
        return Component.literal(text.substring(0, Math.max(0, keep)) + ellipsis);
    }

    private static void drawProgress(GuiGraphics g, int x, int y, int w, int h, float progress, int color) {
        int radius = Math.max(1, h / 2 + 1);
        FoxDraw.roundFill(g, x, y, w, h, radius, TRACK);
        int fillW = Math.max(0, Math.min(w, Math.round(w * progress)));
        if (fillW > 0) {
            FoxDraw.roundFill(g, x, y, Math.max(radius * 2, fillW), h, radius, color);
        }
    }

    private static void drawStatusIcon(GuiGraphics g, int x, int y, int color, Kind kind) {
        int size = 16;
        FoxDraw.roundFill(g, x, y, size, size, 5, FoxPalette.SURFACE_4);
        FoxDraw.roundOutline(g, x, y, size, size, 5, FoxPalette.alpha(color, 0xB0));
        FoxIcon icon = switch (kind) {
            case ACTIVE -> FoxIcon.REFRESH_CW;
            case SUCCESS -> FoxIcon.CHECK;
            case FAILURE -> FoxIcon.CIRCLE_X;
        };
        FoxDraw.iconCentered(g, icon, x, y, size, size, 10, color);
    }

    private static int safeInt(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private record PopupState(Kind kind, Component title, Component detail, int color, float progress) {}

    private enum Kind {
        ACTIVE,
        SUCCESS,
        FAILURE
    }
}
