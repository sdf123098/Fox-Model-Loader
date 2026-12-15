package com.micaftic.morpher.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxShell;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Overlay pages of the model workspace: local import (board 08), local folders and categories
 * (board 09) and the destructive confirmation (board 10).
 *
 * <p>Two controls from the board set do not exist in this mod and are shown as plain statements
 * instead of fake dropdowns: duplicate handling always keeps the existing file, and an import is
 * always a local file read (nothing is uploaded).</p>
 */
final class ModelScreenPanels {
    private final ModernPlayerModelScreen host;

    ModelScreenPanels(ModernPlayerModelScreen host) {
        this.host = host;
    }

    void renderOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        switch (host.STATE.secondaryPanel) {
            case IMPORT -> renderImport(g, mouseX, mouseY);
            case CATEGORIES -> renderCategories(g, mouseX, mouseY);
            case CONFIRM -> renderConfirm(g, mouseX, mouseY);
            default -> {
            }
        }
    }

    private void clearContent(GuiGraphicsExtractor g) {
        FoxShell shell = host.shell();
        // FRAME 本身是半透明的（0xB8171717），单靠它盖不住下面那一帧还画着的模型网格，
        // 二级页就会出现"弹层文字压着卡片缩略图"的重影。这里直接用不透明底色铺满内容区。
        FoxDraw.fill(g, shell.contentX - 4, shell.frameY + 1, shell.contentW + 8,
                shell.frameH - 2, 0xF2171717);
    }

    // ----------------------------------------------------------------- import

    private void renderImport(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        clearContent(g);
        FoxShell shell = host.shell();
        host.drawPageHeader(g, mouseX, mouseY,
                Component.translatable("gui.foxmodelloader.model_panel.import.title"),
                Component.translatable("gui.foxmodelloader.model_panel.import.subtitle"));
        int x = shell.contentX;
        int y = shell.bodyTop + 6;
        int w = shell.contentW;

        FoxDraw.surface(g, x, y, w, 96, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        FoxDraw.icon(g, FoxIcon.FILE_INPUT, x + 20, y + 20, 22, FoxPalette.TEXT_SOFT);
        FoxDraw.textScaled(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.import.pick"), x + 54,
                y + 16, 1.35f, FoxPalette.TEXT);
        FoxDraw.text(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.import.pick.desc"),
                x + 54, y + 40, FoxPalette.TEXT_SOFT);
        int buttonY = y + 60;
        int bx = x + 54;
        bx = actionButton(g, mouseX, mouseY, bx, buttonY,
                Component.translatable("gui.foxmodelloader.model_panel.import.choose"),
                host::chooseImportFile, true);
        actionButton(g, mouseX, mouseY, bx + 8, buttonY,
                Component.translatable("gui.foxmodelloader.model_panel.open_folder"),
                host::openModelFolder, false);

        int rowY = y + 112;
        rowY = infoRow(g, x, rowY, w, mouseX, mouseY,
                "gui.foxmodelloader.model_panel.categories",
                "gui.foxmodelloader.model_panel.import.category.desc",
                host.importCategoryLabel(), host::cycleImportCategory);
        rowY = infoRow(g, x, rowY, w, mouseX, mouseY,
                "gui.foxmodelloader.model_panel.import.duplicate",
                "gui.foxmodelloader.model_panel.import.duplicate.desc",
                Component.translatable("gui.foxmodelloader.model_panel.import.duplicate.value")
                        .getString(), null);
        rowY = infoRow(g, x, rowY, w, mouseX, mouseY,
                "gui.foxmodelloader.model_panel.import.state",
                "gui.foxmodelloader.model_panel.import.state.desc", importStateText(), null);
        infoRow(g, x, rowY, w, mouseX, mouseY,
                "gui.foxmodelloader.model_panel.import.source",
                "gui.foxmodelloader.model_panel.import.source.desc",
                Component.translatable("gui.foxmodelloader.model_panel.import.source.value")
                        .getString(), null);

        int footerY = shell.footerY - 4;
        int confirmW = 96;
        int cancelW = 64;
        int confirmX = shell.rightEdge - confirmW;
        FoxDraw.primaryButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.import.start"), confirmX,
                footerY - 2, confirmW, 20,
                mouseX >= confirmX && mouseX < confirmX + confirmW && mouseY >= footerY - 2
                        && mouseY < footerY + 18);
        host.registerHit(confirmX, footerY - 2, confirmW, 20, null, host::startImport);
        FoxDraw.ghostButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.cancel"),
                confirmX - cancelW - 8, footerY - 2, cancelW, 20,
                mouseX >= confirmX - cancelW - 8 && mouseX < confirmX - 8 && mouseY >= footerY - 2
                        && mouseY < footerY + 18);
        host.registerHit(confirmX - cancelW - 8, footerY - 2, cancelW, 20, null,
                host::backFromSecondary);
        host.setFooterLeft(Component.translatable("gui.foxmodelloader.model_panel.import.note"));
    }

    private String importStateText() {
        if (host.controller.localImportInProgress()) {
            float progress = host.controller.uploadSessionProgress();
            return Math.round(Math.max(0.0f, Math.min(1.0f, progress)) * 100.0f) + "%";
        }
        return Component.translatable("gui.foxmodelloader.model_panel.import.state.idle")
                .getString();
    }

    private int infoRow(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                        String descKey, String value, Runnable action) {
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + 14,
                FoxPalette.TEXT_SOFT);
        int pillW = host.shell().controlW();
        int pillX = x + w - pillW;
        boolean hover = mouseX >= pillX && mouseX < pillX + pillW && mouseY >= y - 2
                && mouseY < y + 16;
        FoxDraw.surface(g, pillX, y - 2, pillW, 18, FoxDraw.RADIUS_CONTROL,
                hover && action != null ? FoxPalette.HOVER : FoxPalette.SURFACE_3,
                FoxPalette.OUTLINE);
        FoxDraw.textCentered(g, host.font(), Component.literal(
                        FoxDraw.ellipsize(host.font(), value, pillW - 12)), pillX + pillW / 2, y + 2,
                FoxPalette.TEXT);
        if (action != null) {
            host.registerHit(pillX, y - 2, pillW, 18, null, action);
        }
        return y + 34;
    }

    private int actionButton(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, Component label,
                             Runnable action, boolean primary) {
        int w = host.font().width(label) + 24;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 20;
        if (primary) {
            FoxDraw.primaryButton(g, host.font(), label, x, y, w, 20, hover);
        } else {
            FoxDraw.ghostButton(g, host.font(), label, x, y, w, 20, hover);
            FoxDraw.roundOutline(g, x, y, w, 20, FoxDraw.RADIUS_CONTROL, FoxPalette.OUTLINE);
        }
        host.registerHit(x, y, w, 20, null, action);
        return x + w;
    }

    // ------------------------------------------------------------- categories

    private void renderCategories(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        clearContent(g);
        FoxShell shell = host.shell();
        host.drawPageHeader(g, mouseX, mouseY,
                Component.translatable("gui.foxmodelloader.model_panel.categories.title"),
                Component.translatable("gui.foxmodelloader.model_panel.categories.subtitle"));
        int x = shell.contentX;
        int y = shell.bodyTop + 6;
        int w = shell.contentW;

        FoxDraw.surface(g, x, y, w, 26, FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_3,
                FoxPalette.OUTLINE);
        if (host.categoryEditBox != null) {
            host.categoryEditBox.setX(x + 8);
            host.categoryEditBox.setY(y + 5);
            host.categoryEditBox.setWidth(w - 48);
            host.categoryEditBox.extractWidgetRenderState(g, mouseX, mouseY, 0.0f);
        }
        int plusX = x + w - 28;
        boolean plusHover = mouseX >= plusX && mouseX < plusX + 20 && mouseY >= y + 3
                && mouseY < y + 23;
        FoxDraw.icon(g, FoxIcon.PLUS, plusX + 4, y + 7, 12,
                plusHover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        host.registerHit(plusX, y + 3, 20, 20,
                Component.translatable("gui.foxmodelloader.model_panel.create"),
                host::createCategoryFromInput);

        int tableTop = y + 36;
        int tableH = shell.bodyBottom - tableTop - 32;
        FoxDraw.roundFill(g, x, tableTop, w, 22, FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_2);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.category"),
                x + 10, tableTop + 7, FoxPalette.TEXT_FAINT);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.count"),
                x + Math.round(w * 0.42f), tableTop + 7, FoxPalette.TEXT_FAINT);
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.path"),
                x + Math.round(w * 0.58f), tableTop + 7, FoxPalette.TEXT_FAINT);

        List<String> rows = new ArrayList<>();
        rows.add("");
        rows.addAll(host.controller.listCategories());
        int listTop = tableTop + 26;
        int rowH = 40;
        FoxDraw.surface(g, x, listTop, w, tableH, FoxDraw.RADIUS_PANEL, FoxPalette.SURFACE_1,
                FoxPalette.OUTLINE);
        int visible = Math.max(1, (tableH - 8) / rowH);
        int maxScroll = Math.max(0, rows.size() - visible);
        host.STATE.categoryScroll = Math.max(0, Math.min(maxScroll, host.STATE.categoryScroll));
        for (int i = 0; i < visible && host.STATE.categoryScroll + i < rows.size(); i++) {
            String category = rows.get(host.STATE.categoryScroll + i);
            int rowY = listTop + 4 + i * rowH;
            boolean selected = category.equals(host.STATE.categoryEditText);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= rowY
                    && mouseY < rowY + rowH - 4;
            FoxDraw.roundFill(g, x, rowY, w, rowH - 4, FoxDraw.RADIUS_CARD,
                    selected ? FoxPalette.ACCENT_WASH : hover ? FoxPalette.SURFACE_3
                            : FoxPalette.SURFACE_2);
            String display = category.isBlank()
                    ? Component.translatable("gui.foxmodelloader.model_panel.all_models").getString()
                    : category;
            FoxDraw.text(g, host.font(), Component.literal(display), x + 12, rowY + 8,
                    FoxPalette.TEXT);
            int count = category.isBlank() ? host.controller.availableModelCount()
                    : host.countModelsInCategory(category);
            FoxDraw.text(g, host.font(), Component.literal(String.valueOf(count)),
                    x + Math.round(w * 0.42f), rowY + 8, FoxPalette.TEXT_SOFT);
            FoxDraw.text(g, host.font(), Component.literal(FoxDraw.ellipsize(host.font(),
                            category.isBlank()
                                    ? Component.translatable(
                                            "gui.foxmodelloader.model_panel.root_path").getString()
                                    : "custom / " + category,
                            Math.round(w * 0.4f))), x + Math.round(w * 0.58f), rowY + 8,
                    FoxPalette.TEXT_SOFT);
            String target = category;
            host.registerHit(x, rowY, w, rowH - 4, null, () -> {
                host.STATE.categoryEditText = target;
                host.rebuildWidgets();
            });
        }

        int footerY = shell.footerY - 4;
        FoxDraw.text(g, host.font(), Component.translatable("gui.foxmodelloader.model_panel.move_to",
                        host.STATE.categoryEditText.isBlank()
                                ? Component.translatable("gui.foxmodelloader.model_panel.all_models")
                                        .getString()
                                : host.STATE.categoryEditText), shell.contentX, footerY,
                FoxPalette.TEXT_SOFT);
        int confirmW = 96;
        int cancelW = 64;
        int confirmX = shell.rightEdge - confirmW;
        FoxDraw.primaryButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.move_selected"), confirmX,
                footerY - 2, confirmW, 20,
                mouseX >= confirmX && mouseX < confirmX + confirmW && mouseY >= footerY - 2
                        && mouseY < footerY + 18);
        host.registerHit(confirmX, footerY - 2, confirmW, 20, null, host::moveSelectionToCategory);
        FoxDraw.ghostButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.cancel"),
                confirmX - cancelW - 8, footerY - 2, cancelW, 20,
                mouseX >= confirmX - cancelW - 8 && mouseX < confirmX - 8 && mouseY >= footerY - 2
                        && mouseY < footerY + 18);
        host.registerHit(confirmX - cancelW - 8, footerY - 2, cancelW, 20, null,
                host::backFromSecondary);
    }

    // ---------------------------------------------------------------- confirm

    private void renderConfirm(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int count = Math.max(1, host.selectedModelIds().size());
        int cardW = Math.min(440, this.host.width - 40);
        int cardH = 215;
        int x = (this.host.width - cardW) / 2;
        int y = (this.host.height - cardH) / 2;
        FoxDraw.scrim(g, this.host.width, this.host.height, 0x76000000);
        FoxDraw.surface(g, x, y, cardW, cardH, FoxDraw.RADIUS_SHELL, FoxPalette.MODAL,
                0x22FFFFFF);
        FoxDraw.textScaled(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.confirm_delete", count),
                x + 20, y + 20, 1.35f, FoxPalette.TEXT);
        FoxDraw.text(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.confirm_delete.desc"),
                x + 20, y + 54, FoxPalette.TEXT_SOFT);
        String names = host.selectedModelNames();
        FoxDraw.text(g, host.font(),
                Component.literal(FoxDraw.ellipsize(host.font(), names, cardW - 40)), x + 20,
                y + 80, FoxPalette.TEXT_SOFT);
        FoxDraw.text(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.confirm_delete.source"),
                x + 20, y + 108, FoxPalette.TEXT_FAINT);
        // Registered before the buttons so the buttons stay on top of the blocking layer.
        host.registerHit(0, 0, this.host.width, this.host.height, null, () -> {
        });

        int buttonY = y + cardH - 46;
        int confirmW = 96;
        int cancelW = 64;
        int confirmX = x + cardW - 20 - confirmW;
        FoxDraw.primaryButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.confirm_delete.action"),
                confirmX, buttonY, confirmW, 22,
                mouseX >= confirmX && mouseX < confirmX + confirmW && mouseY >= buttonY
                        && mouseY < buttonY + 22);
        host.registerHit(confirmX, buttonY, confirmW, 22, null, host::deleteSelectedModels);
        FoxDraw.ghostButton(g, host.font(),
                Component.translatable("gui.foxmodelloader.model_panel.cancel"),
                confirmX - cancelW - 8, buttonY, cancelW, 22,
                mouseX >= confirmX - cancelW - 8 && mouseX < confirmX - 8 && mouseY >= buttonY
                        && mouseY < buttonY + 22);
        host.registerHit(confirmX - cancelW - 8, buttonY, cancelW, 22, null,
                host::backFromSecondary);
    }
}
