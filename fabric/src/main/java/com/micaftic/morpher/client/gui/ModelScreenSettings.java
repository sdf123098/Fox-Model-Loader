package com.micaftic.morpher.client.gui;

import java.util.Locale;

import com.micaftic.morpher.client.PrivacyMode;
import com.micaftic.morpher.client.gui.design.FoxDraw;
import com.micaftic.morpher.client.gui.design.FoxIcon;
import com.micaftic.morpher.client.gui.design.FoxPalette;
import com.micaftic.morpher.client.gui.design.FoxShell;
import com.micaftic.morpher.config.ExtraPlayerRenderConfig;
import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.config.LoadingStateConfig;
import com.micaftic.morpher.config.ServerConfig;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Settings section of the Fox interface (boards 11-18).
 *
 * <p>The board set was drawn for a different product, so four controls it shows (font picker,
 * panel opacity, background blur amount, explicit interface scale) have no counterpart in this
 * mod. They are replaced by the settings this mod actually owns: picker style, model-ID display,
 * native SIMD policy, animation distance LOD and the audio cache budget. Every remaining row is
 * wired to its real {@code GeneralConfig} / {@code ExtraPlayerRenderConfig} key.</p>
 */
final class ModelScreenSettings {
    private int rowH() {
        return host.shell().rowHeight();
    }

    private static final int SUB_ROW_H = 14;

    private final ModernPlayerModelScreen host;

    ModelScreenSettings(ModernPlayerModelScreen host) {
        this.host = host;
    }

    /** Sub-navigation labels, in board order. */
    private static final String[] GROUP_KEYS = {
            "gui.foxmodelloader.model_panel.setting_group.general",
            "gui.foxmodelloader.model_panel.setting_group.appearance",
            "gui.foxmodelloader.model_panel.setting_group.rendering",
            "gui.foxmodelloader.model_panel.setting_group.performance",
            "gui.foxmodelloader.model_panel.setting_group.cache",
            "gui.foxmodelloader.model_panel.setting_group.developer"
    };

    private static final ModelPanelState.SettingGroup[] GROUPS = {
            ModelPanelState.SettingGroup.GENERAL,
            ModelPanelState.SettingGroup.APPEARANCE,
            ModelPanelState.SettingGroup.RENDERING,
            ModelPanelState.SettingGroup.PERFORMANCE,
            ModelPanelState.SettingGroup.CACHE,
            ModelPanelState.SettingGroup.DEVELOPER
    };

    void render(GuiGraphics g, int mouseX, int mouseY) {
        FoxShell shell = host.shell();
        ModelPanelState state = host.STATE;
        boolean chips = shell.compactSubNav;
        for (int i = 0; i < GROUPS.length; i++) {
            int[] slot = chips ? shell.subNavChip(i, GROUPS.length) : shell.subNavSlot(i);
            boolean selected = state.settingGroup == GROUPS[i];
            boolean hover = mouseX >= slot[0] && mouseX < slot[0] + slot[2]
                    && mouseY >= slot[1] && mouseY < slot[1] + slot[3];
            if (selected) {
                FoxDraw.fill(g, slot[0], slot[1], 2, slot[3], FoxPalette.ACCENT);
            } else if (hover) {
                FoxDraw.fill(g, slot[0] + 2, slot[1], slot[2] - 2, slot[3], FoxPalette.SURFACE_1);
            }
            FoxDraw.text(g, host.font(), Component.translatable(GROUP_KEYS[i]), slot[0] + 10,
                    slot[1] + 7, selected ? FoxPalette.TEXT : hover ? FoxPalette.TEXT_SOFT
                            : FoxPalette.TEXT_FAINT);
            int index = i;
            host.registerHit(slot[0], slot[1], slot[2], slot[3], null, () -> {
                state.settingGroup = GROUPS[index];
                state.settingsScroll = 0;
            });
        }

        int contentX = shell.settingsContentX();
        int contentW = shell.settingsContentW();
        int top = shell.settingsBodyTop();
        int bottom = shell.bodyBottom;
        FoxDraw.textScaled(g, host.font(), Component.translatable(GROUP_KEYS[indexOf(state.settingGroup)]),
                contentX, shell.frameY + 8, 1.5f, FoxPalette.TEXT);

        int innerTop = top + 10;
        FoxDraw.fill(g, contentX, innerTop, contentW, bottom - innerTop, FoxPalette.SURFACE_1);
        int baseY = innerTop + 10 - state.settingsScroll;
        g.enableScissor(contentX, innerTop, contentX + contentW, bottom);
        Groups.draw(this, g, state.settingGroup, contentX + 12, baseY, contentW - 24, mouseX,
                mouseY);
        g.disableScissor();
        if (!shell.compactSubNav) {
            FoxDraw.vline(g, shell.settingsContentX() - 8, shell.frameY + 32,
                    shell.frameH - 60, FoxPalette.DIVIDER);
        }
    }

    private static int indexOf(ModelPanelState.SettingGroup group) {
        for (int i = 0; i < GROUPS.length; i++) {
            if (GROUPS[i] == group) {
                return i;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ rows

    boolean rowVisible(int y) {
        return y + rowH() > host.shell().bodyTop - 4 && y < host.shell().bodyBottom;
    }

    int contentHeight(int rows) {
        return rows * rowH() + 20;
    }

    private void rowBackground(GuiGraphics g, int x, int y, int w, boolean hover) {
        if (hover) {
            FoxDraw.fill(g, x - 6, y - 4, w + 12, rowH() - 2, FoxPalette.SURFACE_1);
        }
    }

    void boolRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                 String descKey, boolean value, Runnable toggle) {
        if (!rowVisible(y)) {
            return;
        }
        boolean hover = inRow(x, y, w, mouseX, mouseY);
        rowBackground(g, x, y, w, hover);
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        FoxDraw.toggle(g, x + w - 24, y + 2, value, hover);
        host.registerHit(x, y - 4, w, rowH() - 2, null, toggle);
    }

    void dropdownRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                     String descKey, String value, Runnable cycle) {
        if (!rowVisible(y)) {
            return;
        }
        FoxShell shell = host.shell();
        boolean hover = inRow(x, y, w, mouseX, mouseY);
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        int pillW = shell.controlW();
        int pillX = x + w - pillW;
        FoxDraw.dropdown(g, host.font(), Component.literal(value), pillX, y - 2, pillW, 18, hover, false);
        host.registerHit(pillX, y - 2, pillW, 18, null, cycle);
    }

    void stepperRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                    String descKey, String value, Runnable decrement, Runnable increment) {
        if (!rowVisible(y)) {
            return;
        }
        FoxShell shell = host.shell();
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        int pillW = shell.controlW();
        int pillX = x + w - pillW;
        boolean hoverMinus = mouseX >= pillX && mouseX < pillX + 18 && mouseY >= y - 2
                && mouseY < y + 16;
        boolean hoverPlus = mouseX >= pillX + pillW - 18 && mouseX < pillX + pillW && mouseY >= y - 2
                && mouseY < y + 16;
        FoxDraw.fill(g, pillX, y - 2, pillW, 18, FoxPalette.SURFACE_3);
        FoxDraw.outline(g, pillX, y - 2, pillW, 18, FoxPalette.OUTLINE);
        FoxDraw.icon(g, FoxIcon.CHEVRON_LEFT, pillX + 4, y + 2, 10,
                hoverMinus ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.icon(g, FoxIcon.CHEVRON_RIGHT, pillX + pillW - 14, y + 2, 10,
                hoverPlus ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.textCentered(g, host.font(), Component.literal(value), pillX + pillW / 2, y + 2,
                FoxPalette.TEXT);
        host.registerHit(pillX, y - 2, 18, 18, null, decrement);
        host.registerHit(pillX + pillW - 18, y - 2, 18, 18, null, increment);
    }

    void sliderRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                   String descKey, float value, String valueText, java.util.function.IntConsumer set) {
        if (!rowVisible(y)) {
            return;
        }
        FoxShell shell = host.shell();
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        int sliderW = shell.controlW();
        int sliderX = x + w - sliderW;
        boolean hover = mouseX >= sliderX && mouseX < sliderX + sliderW && mouseY >= y - 2
                && mouseY < y + 16;
        FoxDraw.slider(g, sliderX, y, sliderW - 34, value, hover);
        FoxDraw.textRight(g, host.font(), Component.literal(valueText), x + w - 2, y + 2,
                FoxPalette.TEXT_SOFT);
        host.registerHit(sliderX, y - 3, sliderW - 30, 16, null,
                () -> set.accept(Math.round((float) (mouseX - sliderX) / Math.max(1, sliderW - 34)
                        * 100.0f)));
    }

    void actionRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                   String descKey, String actionText, Runnable action) {
        if (!rowVisible(y)) {
            return;
        }
        boolean hover = inRow(x, y, w, mouseX, mouseY);
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y,
                hover ? FoxPalette.TEXT : FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        // 文案自带 "›"（「打开 ›」「重置 ›」），行尾再画一个就成了双箭头；箭头原来还在 x+w+3（界外）。
        String actionLabel = actionText.replaceAll("\\s*[›>»]+\\s*$", "");
        int textW = host.font().width(actionLabel);
        int iconX = x + w - 9;
        FoxDraw.text(g, host.font(), Component.literal(actionLabel), iconX - 4 - textW, y + 1,
                hover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.icon(g, FoxIcon.CHEVRON_RIGHT, iconX, y + 2, 9,
                hover ? FoxPalette.ACCENT : FoxPalette.TEXT_FAINT);
        host.registerHit(x, y - 4, w, rowH() - 2, null, action);
    }

    void sectionRow(GuiGraphics g, int x, int y, int w, String labelKey) {
        if (!rowVisible(y)) {
            return;
        }
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y + 2,
                FoxPalette.TEXT_FAINT);
        FoxDraw.hline(g, x, y + 14, w, FoxPalette.DIVIDER);
    }

    void segmentedRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                      String descKey, Component left, Component right, boolean leftSelected,
                      Runnable selectLeft, Runnable selectRight) {
        if (!rowVisible(y)) {
            return;
        }
        FoxShell shell = host.shell();
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        int segW = shell.controlW();
        int segX = x + w - segW;
        boolean hoverLeft = mouseX >= segX && mouseX < segX + segW / 2 && mouseY >= y - 2
                && mouseY < y + 16;
        boolean hoverRight = mouseX >= segX + segW / 2 && mouseX < segX + segW && mouseY >= y - 2
                && mouseY < y + 16;
        FoxDraw.segmented(g, host.font(), left, right, segX, y - 2, segW, 18, leftSelected, hoverLeft,
                hoverRight);
        host.registerHit(segX, y - 2, segW / 2, 18, null, selectLeft);
        host.registerHit(segX + segW / 2, y - 2, segW - segW / 2, 18, null, selectRight);
    }

    private boolean inRow(int x, int y, int w, int mouseX, int mouseY) {
        return mouseX >= x - 6 && mouseX < x + w + 6 && mouseY >= y - 4 && mouseY < y + rowH() - 6;
    }

    // -------------------------------------------------------------- group data

    /** Declarative row list per group, built on every frame (cheap, and always current). */
    private static final class Groups {
        private Groups() {
        }

        static void draw(ModelScreenSettings view, GuiGraphics g, ModelPanelState.SettingGroup group,
                         int x, int y, int w, int mouseX, int mouseY) {
            switch (group) {
                case GENERAL -> general(view, g, x, y, w, mouseX, mouseY);
                case APPEARANCE -> appearance(view, g, x, y, w, mouseX, mouseY);
                case RENDERING -> rendering(view, g, x, y, w, mouseX, mouseY);
                case PERFORMANCE -> performance(view, g, x, y, w, mouseX, mouseY);
                case CACHE -> cache(view, g, x, y, w, mouseX, mouseY);
                case DEVELOPER -> developer(view, g, x, y, w, mouseX, mouseY);
                default -> {
                }
            }
        }

        private static void general(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                    int mouseX, int mouseY) {
            int i = 0;
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.sound_roulette_message",
                    "gui.foxmodelloader.model_panel.setting.sound_roulette_message.desc",
                    safeBool(GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG),
                    () -> toggle(GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG));
            view.sliderRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.sound_volume",
                    "gui.foxmodelloader.model_panel.setting.sound_volume.desc",
                    (float) (safeDouble(GeneralConfig.SOUND_VOLUME) / 100.0),
                    Math.round(safeDouble(GeneralConfig.SOUND_VOLUME)) + "%",
                    percent -> setDouble(GeneralConfig.SOUND_VOLUME, percent));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_self_model",
                    "gui.foxmodelloader.model_panel.setting.disable_self_model.desc",
                    safeBool(GeneralConfig.DISABLE_SELF_MODEL),
                    () -> toggle(GeneralConfig.DISABLE_SELF_MODEL));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_other_model",
                    "gui.foxmodelloader.model_panel.setting.disable_other_model.desc",
                    safeBool(GeneralConfig.DISABLE_OTHER_MODEL),
                    () -> toggle(GeneralConfig.DISABLE_OTHER_MODEL));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_self_hands",
                    "gui.foxmodelloader.model_panel.setting.disable_self_hands.desc",
                    safeBool(GeneralConfig.DISABLE_SELF_HANDS),
                    () -> toggle(GeneralConfig.DISABLE_SELF_HANDS));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.privacy_mode",
                    "gui.foxmodelloader.model_panel.setting.privacy_mode.desc",
                    PrivacyMode.isConfigured(), () -> {
                        boolean enabled = !PrivacyMode.isConfigured();
                        GeneralConfig.PRIVACY_MODE.set(enabled);
                        GeneralConfig.PRIVACY_MODE.save();
                        PrivacyMode.onConfigChanged(enabled);
                    });
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.loading_state_disabled",
                    "gui.foxmodelloader.model_panel.setting.loading_state_disabled.desc",
                    safeBool(LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN),
                    () -> toggle(LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN));
            view.dropdownRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.loading_state_position",
                    "gui.foxmodelloader.model_panel.setting.loading_state_position.desc",
                    loadingPositionText(), view.host::cycleLoadingPosition);
        }

        private static void appearance(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                       int mouseX, int mouseY) {
            int i = 0;
            view.dropdownRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.picker_style",
                    "gui.foxmodelloader.model_panel.setting.picker_style.desc",
                    view.host.pickerStyleLabel(), view.host::cyclePickerStyle);
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.native_card",
                    "gui.foxmodelloader.model_panel.setting.native_card.desc",
                    view.host.nativeCardEnabled(), view.host::toggleNativeCard);
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.reset_appearance",
                    "gui.foxmodelloader.model_panel.setting.reset_appearance.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.reset")
                            .getString(),
                    () -> {
                        GeneralConfig.MODEL_PICKER_STYLE.set(GeneralConfig.ModelPickerStyle.AUTO);
                        GeneralConfig.MODEL_PICKER_STYLE.save();
                        view.host.STATE.pickerStyle = ModelPickerLayout.Style.AUTO;
                        view.host.STATE.pickerStylePinned = false;
                    });
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.model_settings",
                    "gui.foxmodelloader.model_panel.setting.model_settings.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.open")
                            .getString(),
                    view.host::openSelectedModelSettings);
        }

        private static void rendering(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                      int mouseX, int mouseY) {
            int i = 0;
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.classic_hud_rendering",
                    "gui.foxmodelloader.model_panel.setting.classic_hud_rendering.desc",
                    !safeBool(ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER),
                    () -> toggle(ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.classic_hud_layout",
                    "gui.foxmodelloader.model_panel.setting.classic_hud_layout.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.edit")
                            .getString(),
                    () -> view.host.openHudLayout(false));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.modern_hud_rendering",
                    "gui.foxmodelloader.model_panel.setting.modern_hud_rendering.desc",
                    safeBool(ExtraPlayerRenderConfig.ENABLE_MODERN_HUD_RENDER),
                    () -> toggle(ExtraPlayerRenderConfig.ENABLE_MODERN_HUD_RENDER));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.modern_hud_layout",
                    "gui.foxmodelloader.model_panel.setting.modern_hud_layout.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.edit")
                            .getString(),
                    () -> view.host.openHudLayout(true));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_projectile_model",
                    "gui.foxmodelloader.model_panel.setting.disable_projectile_model.desc",
                    safeBool(GeneralConfig.DISABLE_PROJECTILE_MODEL),
                    () -> toggle(GeneralConfig.DISABLE_PROJECTILE_MODEL));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_vehicle_model",
                    "gui.foxmodelloader.model_panel.setting.disable_vehicle_model.desc",
                    safeBool(GeneralConfig.DISABLE_VEHICLE_MODEL),
                    () -> toggle(GeneralConfig.DISABLE_VEHICLE_MODEL));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_external_fp_anim",
                    "gui.foxmodelloader.model_panel.setting.disable_external_fp_anim.desc",
                    safeBool(GeneralConfig.DISABLE_EXTERNAL_FP_ANIM),
                    () -> toggle(GeneralConfig.DISABLE_EXTERNAL_FP_ANIM));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.shader_glow_compatibility",
                    "gui.foxmodelloader.model_panel.setting.shader_glow_compatibility.desc",
                    safeBool(GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK),
                    () -> toggle(GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_face_culling",
                    "gui.foxmodelloader.model_panel.setting.disable_face_culling.desc",
                    safeBool(GeneralConfig.DISABLE_MODEL_FACE_CULLING),
                    () -> toggle(GeneralConfig.DISABLE_MODEL_FACE_CULLING));
        }

        private static void performance(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                        int mouseX, int mouseY) {
            int i = 0;
            boolean gpu = view.host.controller.gpuRendererSelected();
            view.segmentedRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.config.renderer",
                    "gui.foxmodelloader.model_panel.setting.render_mode.desc",
                    Component.translatable("gui.foxmodelloader.config.renderer.gpu"),
                    Component.translatable("gui.foxmodelloader.config.renderer.compatibility"),
                    gpu, () -> view.host.controller.setRendererMode(true),
                    () -> view.host.controller.setRendererMode(false));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.java_vector_renderer",
                    "gui.foxmodelloader.model_panel.setting.java_vector_renderer.desc",
                    safeBool(GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER),
                    () -> toggle(GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER));
            view.dropdownRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.native_simd_policy",
                    "gui.foxmodelloader.model_panel.setting.native_simd_policy.desc",
                    view.host.controller.nativeSimdPolicy().name(),
                    view.host.controller::cycleNativeSimdPolicy);
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_distance_lod",
                    "gui.foxmodelloader.model_panel.setting.animation_distance_lod.desc",
                    safeBool(GeneralConfig.ANIMATION_DISTANCE_LOD),
                    () -> toggle(GeneralConfig.ANIMATION_DISTANCE_LOD));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.network_bandwidth_limit",
                    "gui.foxmodelloader.model_panel.setting.network_bandwidth_limit.desc",
                    safeBool(ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT),
                    () -> toggle(ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.open_cache",
                    "gui.foxmodelloader.model_panel.setting.open_cache.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.edit")
                            .getString(), () -> {
                        view.host.STATE.settingGroup = ModelPanelState.SettingGroup.CACHE;
                        view.host.STATE.settingsScroll = 0;
                    });
        }

        private static void cache(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                  int mouseX, int mouseY) {
            int i = 0;
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.lazy_model_loading",
                    "gui.foxmodelloader.model_panel.setting.lazy_model_loading.desc",
                    safeBool(GeneralConfig.LAZY_MODEL_LOADING),
                    () -> toggle(GeneralConfig.LAZY_MODEL_LOADING));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.gpu_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.gpu_cache_limit.desc",
                    safeInt(GeneralConfig.MAX_CACHED_GPU_MODELS) + "",
                    () -> stepInt(GeneralConfig.MAX_CACHED_GPU_MODELS, -1, 0, 512),
                    () -> stepInt(GeneralConfig.MAX_CACHED_GPU_MODELS, 1, 0, 512));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.cpu_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.cpu_cache_limit.desc",
                    safeInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS) + "",
                    () -> stepInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS, -4, 1, 512),
                    () -> stepInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS, 4, 1, 512));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.unused_model_ttl",
                    "gui.foxmodelloader.model_panel.setting.unused_model_ttl.desc",
                    safeInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS) + "s",
                    () -> stepInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS, -30, 30, 86400),
                    () -> stepInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS, 30, 30, 86400));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.audio_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.audio_cache_limit.desc",
                    (safeInt(GeneralConfig.AUDIO_CACHE_MAX_BYTES) / (1024 * 1024)) + " MB",
                    () -> stepLong(GeneralConfig.AUDIO_CACHE_MAX_BYTES, -16L * 1024 * 1024,
                            0, 512L * 1024 * 1024),
                    () -> stepLong(GeneralConfig.AUDIO_CACHE_MAX_BYTES, 16L * 1024 * 1024,
                            0, 512L * 1024 * 1024));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.clear_cache",
                    "gui.foxmodelloader.model_panel.setting.clear_cache.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.clear")
                            .getString(), view.host::clearModelCaches);
        }

        private static void developer(ModelScreenSettings view, GuiGraphics g, int x, int y, int w,
                                      int mouseX, int mouseY) {
            int i = 0;
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.show_model_id_first",
                    "gui.foxmodelloader.model_panel.setting.show_model_id_first.desc",
                    safeBool(GeneralConfig.SHOW_MODEL_ID_FIRST),
                    () -> toggle(GeneralConfig.SHOW_MODEL_ID_FIRST));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.developer.action.dump_state",
                    "gui.foxmodelloader.model_panel.developer.action.dump_state.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.export")
                            .getString(), view.host::dumpPanelState);
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.developer.action.reset_state",
                    "gui.foxmodelloader.model_panel.developer.action.reset_state.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.reset")
                            .getString(), view.host::resetPanelState);
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.developer_state_writeback",
                    "gui.foxmodelloader.model_panel.setting.developer_state_writeback.desc",
                    safeBool(GeneralConfig.DEVELOPER_STATE_WRITEBACK),
                    () -> toggle(GeneralConfig.DEVELOPER_STATE_WRITEBACK));
            view.sectionRow(g, x, y + i++ * view.rowH(), w,
                    "gui.foxmodelloader.model_panel.developer.section.logging");
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_debug_log",
                    "gui.foxmodelloader.model_panel.setting.animation_debug_log.desc",
                    safeBool(GeneralConfig.ANIMATION_DEBUG_LOG),
                    () -> toggle(GeneralConfig.ANIMATION_DEBUG_LOG));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_roulette_debug_log",
                    "gui.foxmodelloader.model_panel.setting.animation_roulette_debug_log.desc",
                    safeBool(GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG),
                    () -> toggle(GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.input_debug_log",
                    "gui.foxmodelloader.model_panel.setting.input_debug_log.desc",
                    safeBool(GeneralConfig.INPUT_STATE_DEBUG_LOG),
                    () -> toggle(GeneralConfig.INPUT_STATE_DEBUG_LOG));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.resource_monitor_log",
                    "gui.foxmodelloader.model_panel.setting.resource_monitor_log.desc",
                    safeBool(GeneralConfig.RESOURCE_STATION_MONITOR_LOG),
                    () -> toggle(GeneralConfig.RESOURCE_STATION_MONITOR_LOG));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.config.network_online_debug_log",
                    "gui.foxmodelloader.config.network_online_debug_log.desc",
                    safeBool(GeneralConfig.NETWORK_ONLINE_DEBUG_LOG),
                    () -> toggle(GeneralConfig.NETWORK_ONLINE_DEBUG_LOG));
            view.sectionRow(g, x, y + i++ * view.rowH(), w,
                    "gui.foxmodelloader.model_panel.developer.section.profiling");
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.model_memory_profiler",
                    "gui.foxmodelloader.model_panel.setting.model_memory_profiler.desc",
                    safeBool(GeneralConfig.MODEL_MEMORY_PROFILER),
                    () -> toggle(GeneralConfig.MODEL_MEMORY_PROFILER));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_frame_profiler",
                    "gui.foxmodelloader.model_panel.setting.animation_frame_profiler.desc",
                    safeBool(GeneralConfig.ANIMATION_FRAME_PROFILER),
                    () -> toggle(GeneralConfig.ANIMATION_FRAME_PROFILER));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.import_performance_log",
                    "gui.foxmodelloader.model_panel.setting.import_performance_log.desc",
                    safeBool(GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG),
                    () -> toggle(GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.config.warn_repeated_animation_evaluation",
                    "gui.foxmodelloader.config.warn_repeated_animation_evaluation.desc",
                    safeBool(GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION),
                    () -> toggle(GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION));
        }
    }

    // ------------------------------------------------------------- config glue

    static boolean safeBool(ForgeConfigSpec.BooleanValue value) {
        try {
            return value.get();
        } catch (Exception exception) {
            return false;
        }
    }

    static int safeInt(ForgeConfigSpec.IntValue value) {
        try {
            return value.get();
        } catch (Exception exception) {
            return 0;
        }
    }

    static double safeDouble(ForgeConfigSpec.DoubleValue value) {
        try {
            return value.get();
        } catch (Exception exception) {
            return 0.0;
        }
    }

    private static void toggle(ForgeConfigSpec.BooleanValue value) {
        value.set(!safeBool(value));
        value.save();
    }

    private static void setDouble(ForgeConfigSpec.DoubleValue value, int percent) {
        value.set(Math.max(0.0, Math.min(100.0, percent)));
        value.save();
    }

    private static void stepInt(ForgeConfigSpec.IntValue value, int delta, int min, int max) {
        value.set(Math.max(min, Math.min(max, safeInt(value) + delta)));
        value.save();
    }

    private static void stepLong(ForgeConfigSpec.IntValue value, long delta, long min, long max) {
        long next = Math.max(min, Math.min(max, safeInt(value) + delta));
        value.set((int) next);
        value.save();
    }

    private static String loadingPositionText() {
        try {
            LoadingStateConfig.Position position = LoadingStateConfig.LOADING_STATE_POSITION.get();
            return Component.translatable("gui.foxmodelloader.config.loading_state_position.value."
                    + position.name().toLowerCase(Locale.ROOT)).getString();
        } catch (Exception exception) {
            return "—";
        }
    }
}
