package com.micaftic.morpher.client.gui.design;

import net.minecraft.network.chat.Component;

/** Top-level sections of the Fox interface, in rail order. */
public enum FoxTab {
    MODELS(FoxIcon.BOX, "gui.foxmodelloader.model_panel.model", "gui.foxmodelloader.model_panel.model.desc"),
    FAKE_PLAYERS(FoxIcon.USERS, "gui.foxmodelloader.model_panel.fake_players", "gui.foxmodelloader.model_panel.fake_players.desc"),
    RESOURCE(FoxIcon.GLOBE, "gui.foxmodelloader.resource_station.title", "gui.foxmodelloader.resource_station.title.desc"),
    SETTINGS(FoxIcon.SETTINGS, "gui.foxmodelloader.model_panel.settings", "gui.foxmodelloader.model_panel.settings.desc");

    public final FoxIcon icon;
    public final String labelKey;
    public final String tooltipKey;

    FoxTab(FoxIcon icon, String labelKey, String tooltipKey) {
        this.icon = icon;
        this.labelKey = labelKey;
        this.tooltipKey = tooltipKey;
    }

    public Component label() {
        return Component.translatable(labelKey);
    }

    public Component tooltip() {
        return Component.translatable(tooltipKey);
    }
}
