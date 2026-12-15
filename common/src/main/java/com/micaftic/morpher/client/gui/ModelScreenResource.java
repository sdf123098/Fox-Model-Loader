package com.micaftic.morpher.client.gui;

import java.util.List;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxShell;
import com.micaftic.morpher.client.gui.resource.ModelRepoEntry;
import com.micaftic.morpher.client.gui.resource.download.DownloadQueue;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Resource station section (boards 26-28).
 *
 * <p>The design boards only define the visual hierarchy for this section: the list, the queue,
 * the site editor and the download counters keep using the resource station that already ships
 * with the mod ({@code ResourceStationConfig} + {@code DownloadQueue}). No new network source was
 * invented for the redesign.</p>
 */
final class ModelScreenResource {
    private static final int ROW = 40;
    private static final int QUEUE_ROW = 42;

    private final ModernPlayerModelScreen host;

    ModelScreenResource(ModernPlayerModelScreen host) {
        this.host = host;
    }

    void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        switch (host.STATE.resourcePage) {
            case SITES -> renderSites(g, mouseX, mouseY);
            case DOWNLOADS -> renderDownloads(g, mouseX, mouseY);
            default -> renderBrowse(g, mouseX, mouseY);
        }
    }

    // ---------------------------------------------------------------- browse

    private void renderBrowse(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        FoxShell shell = host.shell();
        int x = shell.contentX;
        int top = shell.bodyTop;
        int bottom = shell.bodyBottom;
        int listW = Math.max(200, Math.round(shell.contentW * 0.66f));
        int panelX = x + listW + 12;
        int panelW = shell.rightEdge - panelX;

        int searchW = Math.min(280, Math.max(120, listW / 2));
        if (host.resourceSearchBox != null) {
            FoxDraw.surface(g, x, shell.toolbarY, searchW, shell.toolbarH, FoxDraw.RADIUS_CONTROL,
                    FoxPalette.SURFACE_2, FoxPalette.OUTLINE);
            host.resourceSearchBox.setX(x);
            host.resourceSearchBox.setY(shell.toolbarY + 2);
            host.resourceSearchBox.setWidth(searchW);
            host.resourceSearchBox.extractWidgetRenderState(g, mouseX, mouseY, 0.0f);
        }
        int bx = x + searchW + 8;
        int by = shell.toolbarY;
        bx = iconButton(g, mouseX, mouseY, bx, by, FoxIcon.REFRESH_CW,
                "gui.foxmodelloader.resource_station.refresh", () -> host.refreshResources(true));
        bx = modePill(g, mouseX, mouseY, bx, by);
        bx = iconButton(g, mouseX, mouseY, bx + 6, by, FoxIcon.SQUARE_CHECK,
                "gui.foxmodelloader.model_panel.multi_select",
                host.controller::toggleResourceMultiSelect);
        bx = iconButton(g, mouseX, mouseY, bx + 6, by, FoxIcon.DOWNLOAD,
                "gui.foxmodelloader.model_panel.queue_selected", host::enqueueSelectedResources);
        iconButton(g, mouseX, mouseY, bx + 6, by, FoxIcon.SETTINGS,
                "gui.foxmodelloader.model_panel.sites", host::openSitesPage);

        // list header
        FoxDraw.roundFill(g, x, top, listW, 22, FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_2);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.resources"),
                x + 10, top + 7, FoxPalette.TEXT);
        int count = host.filteredResources().size();
        FoxDraw.textRight(g, host.font(), Component.literal(count + ""), x + listW - 10, top + 7,
                FoxPalette.TEXT_SOFT);

        int listTop = top + 26;
        int listH = bottom - listTop;
        FoxDraw.surface(g, x, listTop, listW, listH, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        List<ModelRepoEntry> entries = host.filteredResources();
        int rows = Math.max(1, (listH - 8) / ROW);
        int maxScroll = Math.max(0, entries.size() - rows);
        host.STATE.resourceScroll = Math.max(0, Math.min(maxScroll, host.STATE.resourceScroll));
        if (host.STATE.resourceLoading) {
            FoxDraw.textCentered(g, host.font(),
                    Component.translatable("gui.foxmodelloader.resource_station.loading"), x + listW / 2,
                    listTop + 40, FoxPalette.TEXT_SOFT);
        } else if (entries.isEmpty()) {
            FoxDraw.textCentered(g, host.font(),
                    Component.translatable("gui.foxmodelloader.resource_station.no_results"),
                    x + listW / 2, listTop + 40, FoxPalette.TEXT_SOFT);
        } else {
            int rowW = listW - 8;
            for (int i = 0; i < rows && host.STATE.resourceScroll + i < entries.size(); i++) {
                ModelRepoEntry entry = entries.get(host.STATE.resourceScroll + i);
                int rowY = listTop + 4 + i * ROW;
                boolean selected = host.controller.isResourceSelected(entry);
                boolean hover = mouseX >= x + 4 && mouseX < x + 4 + rowW
                        && mouseY >= rowY && mouseY < rowY + ROW - 4;
                FoxDraw.roundFill(g, x + 4, rowY, rowW, ROW - 4, FoxDraw.RADIUS_CARD,
                        selected ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.SURFACE_3
                                : ((i & 1) == 0 ? FoxPalette.SURFACE_2 : 0x00000000));
                if (selected) {
                    FoxDraw.roundFill(g, x + 4, rowY, 2, ROW - 4, 1, FoxPalette.ACCENT);
                }
                FoxDraw.text(g, host.font(), Component.literal(
                                FoxDraw.ellipsize(host.font(), entry.name(), rowW - 60)),
                        x + 12, rowY + 6, FoxPalette.TEXT);
                FoxDraw.text(g, host.font(), Component.literal(FoxDraw.ellipsize(host.font(),
                                host.resourceDetail(entry), rowW - 60)), x + 12, rowY + 21,
                        FoxPalette.TEXT_SOFT);
                FoxDraw.icon(g, host.controller.isQueued(entry) ? FoxIcon.CHECK : FoxIcon.DOWNLOAD,
                        x + 4 + rowW - 22, rowY + 12, 12,
                        host.controller.isQueued(entry) ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
                int hitY = rowY;
                host.registerHit(x + 4, hitY, rowW - 26, ROW - 4, null,
                        () -> host.controller.clickResource(entry));
                host.registerHit(x + 4 + rowW - 26, hitY, 22, ROW - 4, null,
                        () -> host.enqueueResource(entry));
            }
        }

        renderQueue(g, mouseX, mouseY, panelX, listTop, panelW, listH);
    }

    private void renderQueue(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, int h) {
        FoxDraw.surface(g, x, y, w, h, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.downloads"),
                x + 10, y + 8, FoxPalette.TEXT);
        DownloadQueue.Snapshot snapshot = DownloadQueue.snapshot();
        FoxDraw.textRight(g, host.font(),
                Component.literal((snapshot.unfinishedTasks().size() + snapshot.finishedTasks().size())
                        + ""), x + w - 10, y + 8, FoxPalette.TEXT_SOFT);
        int rowY = y + 28;
        List<ModernPlayerModelScreenController.TaskView> rows = host.controller.queueRows();
        if (rows.isEmpty()) {
            FoxDraw.text(g, host.font(),
                    Component.translatable("gui.foxmodelloader.model_panel.no_downloads"), x + 10,
                    rowY + 4, FoxPalette.TEXT_FAINT);
        }
        for (int i = 0; i < rows.size() && rowY + QUEUE_ROW <= y + h - 34; i++) {
            ModernPlayerModelScreenController.TaskView task = rows.get(i);
            FoxDraw.text(g, host.font(), Component.literal(
                            FoxDraw.ellipsize(host.font(), task.name(), w - 56)), x + 10, rowY + 2,
                    FoxPalette.TEXT);
            FoxDraw.textRight(g, host.font(),
                    Component.literal(Math.round(Math.max(0.0f, Math.min(1.0f, task.progress()))
                            * 100.0f) + "%"), x + w - 10, rowY + 2, FoxPalette.TEXT_SOFT);
            FoxDraw.roundFill(g, x + 10, rowY + 16, w - 20, 3, 1, FoxPalette.SURFACE_4);
            FoxDraw.roundFill(g, x + 10, rowY + 16,
                    Math.round((w - 20) * Math.max(0.0f, Math.min(1.0f, task.progress()))), 3, 1,
                    task.color() == 0 ? FoxPalette.ACCENT : task.color());
            rowY += QUEUE_ROW;
        }
        int actionY = y + h - 26;
        boolean hoverClear = mouseX >= x + 8 && mouseX < x + 30 && mouseY >= actionY
                && mouseY < actionY + 18;
        FoxDraw.iconButton(g, FoxIcon.TRASH, x + 8, actionY, 18, hoverClear, false);
        host.registerHit(x + 8, actionY, 18, 18,
                Component.translatable("gui.foxmodelloader.resource_station.clear_finished"),
                host.controller::clearFinishedDownloads);
        boolean hoverCancel = mouseX >= x + 32 && mouseX < x + 54 && mouseY >= actionY
                && mouseY < actionY + 18;
        FoxDraw.iconButton(g, FoxIcon.X, x + 32, actionY, 18, hoverCancel, false);
        host.registerHit(x + 32, actionY, 18, 18,
                Component.translatable("gui.foxmodelloader.model_panel.cancel_current"),
                host.controller::cancelCurrentDownload);
        FoxDraw.text(g, host.font(), Component.literal(
                        FoxDraw.ellipsize(host.font(),
                                Component.translatable("gui.foxmodelloader.model_panel.queue_hint")
                                        .getString(), Math.max(20,
                                        w - 70))),
                x + 58, actionY + 5, FoxPalette.TEXT_FAINT);
    }

    // ----------------------------------------------------------------- sites

    private void renderSites(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        FoxShell shell = host.shell();
        host.drawPageHeader(g, mouseX, mouseY,
                Component.translatable("gui.foxmodelloader.model_panel.sites"),
                Component.translatable("gui.foxmodelloader.model_panel.sites.desc"));
        int x = shell.contentX;
        int y = shell.bodyTop + 10;
        int w = shell.contentW;

        FoxDraw.surface(g, x, y, w, 26, FoxDraw.RADIUS_CONTROL,
                0xE61E1E1E, FoxPalette.OUTLINE);
        if (host.siteEditBox != null) {
            host.siteEditBox.setX(x + 8);
            host.siteEditBox.setY(y + 5);
            host.siteEditBox.setWidth(w - 130);
            host.siteEditBox.extractWidgetRenderState(g, mouseX, mouseY, 0.0f);
        }
        int saveX = x + w - 116;
        FoxDraw.text(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.save_and_refresh"), saveX,
                y + 9, FoxPalette.TEXT);
        host.registerHit(saveX - 4, y + 2, 116, 22, null, host::saveSite);

        int iconY = y + 36;
        int ix = x;
        ix = iconButton(g, mouseX, mouseY, ix, iconY, FoxIcon.PLUS,
                "gui.foxmodelloader.model_panel.add_site", host::saveSite);
        ix = iconButton(g, mouseX, mouseY, ix + 4, iconY, FoxIcon.SAVE,
                "gui.foxmodelloader.model_panel.save", host::saveSite);
        iconButton(g, mouseX, mouseY, ix + 4, iconY, FoxIcon.TRASH,
                "gui.foxmodelloader.model_panel.delete", host::deleteSite);

        int listTop = iconY + 30;
        int listH = shell.bodyBottom - listTop;
        FoxDraw.surface(g, x, listTop, w, listH, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        List<String> urls = host.controller.siteUrls();
        int rows = Math.max(1, (listH - 8) / 44);
        int maxScroll = Math.max(0, urls.size() - rows);
        host.STATE.sitesScroll = Math.max(0, Math.min(maxScroll, host.STATE.sitesScroll));
        FoxDraw.textRight(g, host.font(), Component.literal(urls.size() + ""), x + w - 10,
                listTop + 6, FoxPalette.TEXT_FAINT);
        for (int i = 0; i < rows && host.STATE.sitesScroll + i < urls.size(); i++) {
            String url = urls.get(host.STATE.sitesScroll + i);
            int rowY = listTop + 4 + i * 44;
            boolean selected = url.equals(host.controller.selectedSite());
            boolean hover = mouseX >= x + 4 && mouseX < x + w - 4 && mouseY >= rowY
                    && mouseY < rowY + 40;
            FoxDraw.roundFill(g, x + 4, rowY, w - 8, 40, FoxDraw.RADIUS_CARD,
                    selected ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.SURFACE_3
                            : FoxPalette.SURFACE_2);
            if (selected) {
                FoxDraw.roundFill(g, x + 4, rowY, 2, 40, 1, FoxPalette.ACCENT);
            }
            FoxDraw.text(g, host.font(), Component.literal(
                            FoxDraw.ellipsize(host.font(), url, w - 24)), x + 12, rowY + 8,
                    FoxPalette.TEXT);
            FoxDraw.text(g, host.font(), Component.translatable(selected
                            ? "gui.foxmodelloader.model_panel.current_site"
                            : "gui.foxmodelloader.model_panel.click_to_switch"), x + 12,
                    rowY + 22, FoxPalette.TEXT_SOFT);
            host.registerHit(x + 4, rowY, w - 8, 40, null, () -> host.selectSite(url));
        }
        host.setFooterLeft(Component.translatable("gui.foxmodelloader.model_panel.sites.note"));
    }

    // ------------------------------------------------------------- downloads

    private void renderDownloads(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        FoxShell shell = host.shell();
        host.drawPageHeader(g, mouseX, mouseY,
                Component.translatable("gui.foxmodelloader.model_panel.downloads"),
                Component.translatable("gui.foxmodelloader.model_panel.downloads.desc"));
        int x = shell.contentX;
        int y = shell.bodyTop + 6;
        int w = shell.contentW;
        DownloadQueue.Snapshot snapshot = DownloadQueue.snapshot();
        int unfinished = snapshot.unfinishedTasks().size();
        int done = (int) snapshot.done();
        int failed = (int) snapshot.failed();
        int queued = snapshot.queued();

        int cardW = (w - 3 * 8) / 4;
        statCard(g, x, y, cardW, "gui.foxmodelloader.model_panel.queue.running", unfinished,
                "gui.foxmodelloader.model_panel.queue.running.desc", FoxPalette.TEXT);
        statCard(g, x + cardW + 8, y, cardW, "gui.foxmodelloader.model_panel.queue.queued", queued,
                "gui.foxmodelloader.model_panel.queue.queued.desc", FoxPalette.TEXT);
        statCard(g, x + (cardW + 8) * 2, y, cardW, "gui.foxmodelloader.model_panel.queue.done", done,
                "gui.foxmodelloader.model_panel.queue.done.desc", FoxPalette.ACCENT);
        statCard(g, x + (cardW + 8) * 3, y, cardW, "gui.foxmodelloader.model_panel.queue.failed",
                failed, "gui.foxmodelloader.model_panel.queue.failed.desc",
                failed > 0 ? FoxPalette.DANGER : FoxPalette.TEXT);

        int tableTop = y + 72;
        int tableH = shell.bodyBottom - tableTop;
        FoxDraw.surface(g, x, tableTop, w, tableH, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.tasks"),
                x + 10, tableTop + 8, FoxPalette.TEXT);
        FoxDraw.textRight(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.progress"), x + w - 10,
                tableTop + 8, FoxPalette.TEXT_FAINT);
        List<ModernPlayerModelScreenController.TaskView> rows = host.controller.queueRows();
        int rowY = tableTop + 26;
        for (ModernPlayerModelScreenController.TaskView task : rows) {
            if (rowY + 30 > tableTop + tableH - 8) {
                break;
            }
            FoxDraw.roundFill(g, x + 4, rowY, w - 8, 27, FoxDraw.RADIUS_CARD,
                    FoxPalette.SURFACE_2);
            FoxDraw.text(g, host.font(), Component.literal(
                            FoxDraw.ellipsize(host.font(), task.name(), w - 90)), x + 10, rowY + 4,
                    FoxPalette.TEXT);
            FoxDraw.textRight(g, host.font(),
                    Component.literal(Math.round(Math.max(0.0f, Math.min(1.0f, task.progress()))
                            * 100.0f) + "%"), x + w - 10, rowY + 4, FoxPalette.TEXT_SOFT);
            FoxDraw.roundFill(g, x + 10, rowY + 18, w - 20, 3, 1, FoxPalette.SURFACE_4);
            FoxDraw.roundFill(g, x + 10, rowY + 18,
                    Math.round((w - 20) * Math.max(0.0f, Math.min(1.0f, task.progress()))), 3, 1,
                    task.color() == 0 ? FoxPalette.ACCENT : task.color());
            rowY += 30;
        }
        if (rows.isEmpty()) {
            FoxDraw.text(g, host.font(),
                    Component.translatable("gui.foxmodelloader.model_panel.no_downloads"), x + 10,
                    rowY + 4, FoxPalette.TEXT_FAINT);
        }
        host.setFooterLeft(Component.translatable("gui.foxmodelloader.model_panel.downloads.note"));
    }

    private void statCard(GuiGraphicsExtractor g, int x, int y, int w, String labelKey, int value,
                          String descKey, int valueColor) {
        FoxDraw.surface(g, x, y, w, 62, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_2,
                FoxPalette.OUTLINE);
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x + 10, y + 8,
                FoxPalette.TEXT_SOFT);
        FoxDraw.textScaled(g, host.font(), Component.literal(String.valueOf(value)), x + 10, y + 22,
                1.75f, valueColor);
        FoxDraw.text(g, host.font(), Component.translatable(descKey), x + 10, y + 48,
                FoxPalette.TEXT_FAINT);
    }

    // ---------------------------------------------------------------- helpers

    private int iconButton(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, FoxIcon icon,
                           String tooltipKey, Runnable action) {
        int size = host.shell().toolbarH;
        boolean hover = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
        FoxDraw.iconButton(g, icon, x, y, size, hover, false);
        host.registerHit(x, y, size, size, Component.translatable(tooltipKey), action);
        return x + size + 4;
    }

    private int modePill(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y) {
        boolean mainland = host.controller.mainlandChinaMode();
        Component label = Component.translatable(mainland
                ? "gui.foxmodelloader.resource_station.mode.mainland"
                : "gui.foxmodelloader.resource_station.mode.native");
        int w = Math.max(52, host.font().width(label) + 18);
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y
                && mouseY < y + host.shell().toolbarH;
        FoxDraw.surface(g, x, y, w, host.shell().toolbarH, FoxDraw.RADIUS_CONTROL,
                mainland ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.HOVER : FoxPalette.SURFACE_3,
                mainland ? FoxPalette.ACCENT_LINE : FoxPalette.OUTLINE);
        FoxDraw.textCentered(g, host.font(), label, x + w / 2, y + (host.shell().toolbarH - 8) / 2,
                mainland ? FoxPalette.ACCENT : FoxPalette.TEXT);
        host.registerHit(x, y, w, host.shell().toolbarH, null, host::toggleResourceMode);
        return x + w + 4;
    }
}
