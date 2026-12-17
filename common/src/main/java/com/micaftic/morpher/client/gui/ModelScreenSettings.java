package com.micaftic.morpher.client.gui;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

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

/**
 * Settings section of the Fox interface (boards 11-18).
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
                FoxDraw.roundFill(g, slot[0], slot[1] + 2, 2, slot[3] - 4, 1, FoxPalette.ACCENT);
            } else if (hover) {
                FoxDraw.roundFill(g, slot[0] + 2, slot[1], slot[2] - 2, slot[3],
                        FoxDraw.RADIUS_CONTROL, FoxPalette.SURFACE_1);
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
                contentX + 12, shell.frameY + 8, 1.5f, FoxPalette.TEXT);

        int innerTop = top + 10;
        // 标题与行文字共用同一条左边界；不再画子导航右侧那条竖分隔线。
        FoxDraw.surface(g, contentX, innerTop, contentW, bottom - innerTop, FoxDraw.RADIUS_PANEL,
                FoxPalette.SURFACE_1, FoxPalette.OUTLINE);
        int baseY = innerTop + 10 - state.settingsScroll;
        g.enableScissor(contentX, innerTop, contentX + contentW, bottom);
        Groups.draw(this, g, state.settingGroup, contentX + 12, baseY, contentW - 24, mouseX,
                mouseY);
        g.disableScissor();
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
            FoxDraw.roundFill(g, x - 6, y - 4, w + 12, rowH() - 2, FoxDraw.RADIUS_CARD,
                    FoxPalette.SURFACE_1);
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
        FoxDraw.toggle(g, x + w - 24, y + 6, value, hover);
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
        FoxDraw.dropdown(g, host.font(), Component.literal(value), pillX, y + 2, pillW, 18, hover, false);
        host.registerHit(pillX, y + 2, pillW, 18, null, cycle);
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
        boolean hoverMinus = mouseX >= pillX && mouseX < pillX + 18 && mouseY >= y + 2
                && mouseY < y + 20;
        boolean hoverPlus = mouseX >= pillX + pillW - 18 && mouseX < pillX + pillW && mouseY >= y + 2
                && mouseY < y + 20;
        FoxDraw.surface(g, pillX, y + 2, pillW, 18, FoxDraw.RADIUS_CONTROL,
                FoxPalette.SURFACE_3, FoxPalette.OUTLINE);
        FoxDraw.icon(g, FoxIcon.CHEVRON_LEFT, pillX + 4, y + 6, 10,
                hoverMinus ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.icon(g, FoxIcon.CHEVRON_RIGHT, pillX + pillW - 14, y + 6, 10,
                hoverPlus ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.textCentered(g, host.font(), Component.literal(value), pillX + pillW / 2, y + 6,
                FoxPalette.TEXT);
        host.registerHit(pillX, y + 2, 18, 18, null, decrement);
        host.registerHit(pillX + pillW - 18, y + 2, 18, 18, null, increment);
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
        boolean hover = mouseX >= sliderX && mouseX < sliderX + sliderW && mouseY >= y + 1
                && mouseY < y + 17;
        FoxDraw.slider(g, sliderX, y + 4, sliderW - 34, value, hover);
        FoxDraw.textRight(g, host.font(), Component.literal(valueText), x + w - 2, y + 6,
                FoxPalette.TEXT_SOFT);
        host.registerHit(sliderX, y + 1, sliderW - 30, 16, null,
                () -> set.accept(Math.round((float) (mouseX - sliderX) / Math.max(1, sliderW - 34)
                        * 100.0f)));
    }

    void actionRow(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, String labelKey,
                   String descKey, String actionText, Runnable action) {
        if (!rowVisible(y)) {
            return;
        }
        boolean hover = inRow(x, y, w, mouseX, mouseY);
        FoxDraw.text(g, host.font(), Component.translatable(labelKey), x, y, FoxPalette.TEXT);
        if (descKey != null) {
            FoxDraw.text(g, host.font(), Component.translatable(descKey), x, y + SUB_ROW_H,
                    FoxPalette.TEXT_SOFT);
        }
        String actionLabel = actionText.replaceAll("\\s*[›>»]+\\s*$", "");
        int textW = host.font().width(actionLabel);
        int iconX = x + w - 9;
        FoxDraw.text(g, host.font(), Component.literal(actionLabel), iconX - 4 - textW, y + 5,
                hover ? FoxPalette.ACCENT : FoxPalette.TEXT_SOFT);
        FoxDraw.icon(g, FoxIcon.CHEVRON_RIGHT, iconX, y + 6, 9,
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
        boolean hoverLeft = mouseX >= segX && mouseX < segX + segW / 2 && mouseY >= y + 2
                && mouseY < y + 20;
        boolean hoverRight = mouseX >= segX + segW / 2 && mouseX < segX + segW && mouseY >= y + 2
                && mouseY < y + 20;
        FoxDraw.segmented(g, host.font(), left, right, segX, y + 2, segW, 18, leftSelected, hoverLeft,
                hoverRight);
        host.registerHit(segX, y + 2, segW / 2, 18, null, selectLeft);
        host.registerHit(segX + segW / 2, y + 2, segW - segW / 2, 18, null, selectRight);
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
                    safeBool(GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG::get),
                    () -> toggle(GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG::get,
                            GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG::set,
                            GeneralConfig.PRINT_ANIMATION_ROULETTE_MSG::save));
            view.sliderRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.sound_volume",
                    "gui.foxmodelloader.model_panel.setting.sound_volume.desc",
                    (float) (safeDouble(GeneralConfig.SOUND_VOLUME::get) / 100.0),
                    Math.round(safeDouble(GeneralConfig.SOUND_VOLUME::get)) + "%",
                    percent -> setDouble(GeneralConfig.SOUND_VOLUME::set,
                            GeneralConfig.SOUND_VOLUME::save, percent));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_self_model",
                    "gui.foxmodelloader.model_panel.setting.disable_self_model.desc",
                    safeBool(GeneralConfig.DISABLE_SELF_MODEL::get),
                    () -> toggle(GeneralConfig.DISABLE_SELF_MODEL::get,
                            GeneralConfig.DISABLE_SELF_MODEL::set,
                            GeneralConfig.DISABLE_SELF_MODEL::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_other_model",
                    "gui.foxmodelloader.model_panel.setting.disable_other_model.desc",
                    safeBool(GeneralConfig.DISABLE_OTHER_MODEL::get),
                    () -> toggle(GeneralConfig.DISABLE_OTHER_MODEL::get,
                            GeneralConfig.DISABLE_OTHER_MODEL::set,
                            GeneralConfig.DISABLE_OTHER_MODEL::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_self_hands",
                    "gui.foxmodelloader.model_panel.setting.disable_self_hands.desc",
                    safeBool(GeneralConfig.DISABLE_SELF_HANDS::get),
                    () -> toggle(GeneralConfig.DISABLE_SELF_HANDS::get,
                            GeneralConfig.DISABLE_SELF_HANDS::set,
                            GeneralConfig.DISABLE_SELF_HANDS::save));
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
                    safeBool(LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN::get),
                    () -> toggle(LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN::get,
                            LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN::set,
                            LoadingStateConfig.DISABLE_LOADING_STATE_SCREEN::save));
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
                    !safeBool(ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER::get),
                    () -> toggle(ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER::get,
                            ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER::set,
                            ExtraPlayerRenderConfig.DISABLE_PLAYER_RENDER::save));
            view.actionRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.classic_hud_layout",
                    "gui.foxmodelloader.model_panel.setting.classic_hud_layout.desc",
                    Component.translatable("gui.foxmodelloader.model_panel.setting.edit")
                            .getString(),
                    view.host::openHudLayout);
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_projectile_model",
                    "gui.foxmodelloader.model_panel.setting.disable_projectile_model.desc",
                    safeBool(GeneralConfig.DISABLE_PROJECTILE_MODEL::get),
                    () -> toggle(GeneralConfig.DISABLE_PROJECTILE_MODEL::get,
                            GeneralConfig.DISABLE_PROJECTILE_MODEL::set,
                            GeneralConfig.DISABLE_PROJECTILE_MODEL::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_vehicle_model",
                    "gui.foxmodelloader.model_panel.setting.disable_vehicle_model.desc",
                    safeBool(GeneralConfig.DISABLE_VEHICLE_MODEL::get),
                    () -> toggle(GeneralConfig.DISABLE_VEHICLE_MODEL::get,
                            GeneralConfig.DISABLE_VEHICLE_MODEL::set,
                            GeneralConfig.DISABLE_VEHICLE_MODEL::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_external_fp_anim",
                    "gui.foxmodelloader.model_panel.setting.disable_external_fp_anim.desc",
                    safeBool(GeneralConfig.DISABLE_EXTERNAL_FP_ANIM::get),
                    () -> toggle(GeneralConfig.DISABLE_EXTERNAL_FP_ANIM::get,
                            GeneralConfig.DISABLE_EXTERNAL_FP_ANIM::set,
                            GeneralConfig.DISABLE_EXTERNAL_FP_ANIM::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.shader_glow_compatibility",
                    "gui.foxmodelloader.model_panel.setting.shader_glow_compatibility.desc",
                    safeBool(GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK::get),
                    () -> toggle(GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK::get,
                            GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK::set,
                            GeneralConfig.DISABLE_MODEL_GLOW_IN_SHADERPACK::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.disable_face_culling",
                    "gui.foxmodelloader.model_panel.setting.disable_face_culling.desc",
                    safeBool(GeneralConfig.DISABLE_MODEL_FACE_CULLING::get),
                    () -> toggle(GeneralConfig.DISABLE_MODEL_FACE_CULLING::get,
                            GeneralConfig.DISABLE_MODEL_FACE_CULLING::set,
                            GeneralConfig.DISABLE_MODEL_FACE_CULLING::save));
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
                    safeBool(GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER::get),
                    () -> toggle(GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER::get,
                            GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER::set,
                            GeneralConfig.EXPERIMENTAL_JAVA_VECTOR_RENDERER::save));
            view.dropdownRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.native_simd_policy",
                    "gui.foxmodelloader.model_panel.setting.native_simd_policy.desc",
                    view.host.controller.nativeSimdPolicy().name(),
                    view.host.controller::cycleNativeSimdPolicy);
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_distance_lod",
                    "gui.foxmodelloader.model_panel.setting.animation_distance_lod.desc",
                    safeBool(GeneralConfig.ANIMATION_DISTANCE_LOD::get),
                    () -> toggle(GeneralConfig.ANIMATION_DISTANCE_LOD::get,
                            GeneralConfig.ANIMATION_DISTANCE_LOD::set,
                            GeneralConfig.ANIMATION_DISTANCE_LOD::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.network_bandwidth_limit",
                    "gui.foxmodelloader.model_panel.setting.network_bandwidth_limit.desc",
                    safeBool(ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT::get),
                    () -> toggle(ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT::get,
                            ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT::set,
                            ServerConfig.ENABLE_GLOBAL_BANDWIDTH_LIMIT::save));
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
                    safeBool(GeneralConfig.LAZY_MODEL_LOADING::get),
                    () -> toggle(GeneralConfig.LAZY_MODEL_LOADING::get,
                            GeneralConfig.LAZY_MODEL_LOADING::set,
                            GeneralConfig.LAZY_MODEL_LOADING::save));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.gpu_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.gpu_cache_limit.desc",
                    safeInt(GeneralConfig.MAX_CACHED_GPU_MODELS::get) + "",
                    () -> stepInt(GeneralConfig.MAX_CACHED_GPU_MODELS::get,
                            GeneralConfig.MAX_CACHED_GPU_MODELS::set,
                            GeneralConfig.MAX_CACHED_GPU_MODELS::save, -1, 0, 512),
                    () -> stepInt(GeneralConfig.MAX_CACHED_GPU_MODELS::get,
                            GeneralConfig.MAX_CACHED_GPU_MODELS::set,
                            GeneralConfig.MAX_CACHED_GPU_MODELS::save, 1, 0, 512));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.cpu_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.cpu_cache_limit.desc",
                    safeInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS::get) + "",
                    () -> stepInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS::get,
                            GeneralConfig.MAX_RESIDENT_CPU_MODELS::set,
                            GeneralConfig.MAX_RESIDENT_CPU_MODELS::save, -4, 1, 512),
                    () -> stepInt(GeneralConfig.MAX_RESIDENT_CPU_MODELS::get,
                            GeneralConfig.MAX_RESIDENT_CPU_MODELS::set,
                            GeneralConfig.MAX_RESIDENT_CPU_MODELS::save, 4, 1, 512));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.unused_model_ttl",
                    "gui.foxmodelloader.model_panel.setting.unused_model_ttl.desc",
                    safeInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS::get) + "s",
                    () -> stepInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS::get,
                            GeneralConfig.UNUSED_MODEL_TTL_SECONDS::set,
                            GeneralConfig.UNUSED_MODEL_TTL_SECONDS::save, -30, 30, 86400),
                    () -> stepInt(GeneralConfig.UNUSED_MODEL_TTL_SECONDS::get,
                            GeneralConfig.UNUSED_MODEL_TTL_SECONDS::set,
                            GeneralConfig.UNUSED_MODEL_TTL_SECONDS::save, 30, 30, 86400));
            view.stepperRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.audio_cache_limit",
                    "gui.foxmodelloader.model_panel.setting.audio_cache_limit.desc",
                    (safeInt(GeneralConfig.AUDIO_CACHE_MAX_BYTES::get) / (1024 * 1024)) + " MB",
                    () -> stepLong(GeneralConfig.AUDIO_CACHE_MAX_BYTES::get,
                            GeneralConfig.AUDIO_CACHE_MAX_BYTES::set,
                            GeneralConfig.AUDIO_CACHE_MAX_BYTES::save,
                            -16L * 1024 * 1024, 0, 512L * 1024 * 1024),
                    () -> stepLong(GeneralConfig.AUDIO_CACHE_MAX_BYTES::get,
                            GeneralConfig.AUDIO_CACHE_MAX_BYTES::set,
                            GeneralConfig.AUDIO_CACHE_MAX_BYTES::save,
                            16L * 1024 * 1024, 0, 512L * 1024 * 1024));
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
                    safeBool(GeneralConfig.SHOW_MODEL_ID_FIRST::get),
                    () -> toggle(GeneralConfig.SHOW_MODEL_ID_FIRST::get,
                            GeneralConfig.SHOW_MODEL_ID_FIRST::set,
                            GeneralConfig.SHOW_MODEL_ID_FIRST::save));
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
                    safeBool(GeneralConfig.DEVELOPER_STATE_WRITEBACK::get),
                    () -> toggle(GeneralConfig.DEVELOPER_STATE_WRITEBACK::get,
                            GeneralConfig.DEVELOPER_STATE_WRITEBACK::set,
                            GeneralConfig.DEVELOPER_STATE_WRITEBACK::save));
            view.sectionRow(g, x, y + i++ * view.rowH(), w,
                    "gui.foxmodelloader.model_panel.developer.section.logging");
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_debug_log",
                    "gui.foxmodelloader.model_panel.setting.animation_debug_log.desc",
                    safeBool(GeneralConfig.ANIMATION_DEBUG_LOG::get),
                    () -> toggle(GeneralConfig.ANIMATION_DEBUG_LOG::get,
                            GeneralConfig.ANIMATION_DEBUG_LOG::set,
                            GeneralConfig.ANIMATION_DEBUG_LOG::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_roulette_debug_log",
                    "gui.foxmodelloader.model_panel.setting.animation_roulette_debug_log.desc",
                    safeBool(GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG::get),
                    () -> toggle(GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG::get,
                            GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG::set,
                            GeneralConfig.ANIMATION_ROULETTE_DEBUG_LOG::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.input_debug_log",
                    "gui.foxmodelloader.model_panel.setting.input_debug_log.desc",
                    safeBool(GeneralConfig.INPUT_STATE_DEBUG_LOG::get),
                    () -> toggle(GeneralConfig.INPUT_STATE_DEBUG_LOG::get,
                            GeneralConfig.INPUT_STATE_DEBUG_LOG::set,
                            GeneralConfig.INPUT_STATE_DEBUG_LOG::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.resource_monitor_log",
                    "gui.foxmodelloader.model_panel.setting.resource_monitor_log.desc",
                    safeBool(GeneralConfig.RESOURCE_STATION_MONITOR_LOG::get),
                    () -> toggle(GeneralConfig.RESOURCE_STATION_MONITOR_LOG::get,
                            GeneralConfig.RESOURCE_STATION_MONITOR_LOG::set,
                            GeneralConfig.RESOURCE_STATION_MONITOR_LOG::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.config.network_online_debug_log",
                    "gui.foxmodelloader.config.network_online_debug_log.desc",
                    safeBool(GeneralConfig.NETWORK_ONLINE_DEBUG_LOG::get),
                    () -> toggle(GeneralConfig.NETWORK_ONLINE_DEBUG_LOG::get,
                            GeneralConfig.NETWORK_ONLINE_DEBUG_LOG::set,
                            GeneralConfig.NETWORK_ONLINE_DEBUG_LOG::save));
            view.sectionRow(g, x, y + i++ * view.rowH(), w,
                    "gui.foxmodelloader.model_panel.developer.section.profiling");
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.model_memory_profiler",
                    "gui.foxmodelloader.model_panel.setting.model_memory_profiler.desc",
                    safeBool(GeneralConfig.MODEL_MEMORY_PROFILER::get),
                    () -> toggle(GeneralConfig.MODEL_MEMORY_PROFILER::get,
                            GeneralConfig.MODEL_MEMORY_PROFILER::set,
                            GeneralConfig.MODEL_MEMORY_PROFILER::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.animation_frame_profiler",
                    "gui.foxmodelloader.model_panel.setting.animation_frame_profiler.desc",
                    safeBool(GeneralConfig.ANIMATION_FRAME_PROFILER::get),
                    () -> toggle(GeneralConfig.ANIMATION_FRAME_PROFILER::get,
                            GeneralConfig.ANIMATION_FRAME_PROFILER::set,
                            GeneralConfig.ANIMATION_FRAME_PROFILER::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.model_panel.setting.import_performance_log",
                    "gui.foxmodelloader.model_panel.setting.import_performance_log.desc",
                    safeBool(GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG::get),
                    () -> toggle(GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG::get,
                            GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG::set,
                            GeneralConfig.MODEL_IMPORT_PERFORMANCE_LOG::save));
            view.boolRow(g, x, y + i++ * view.rowH(), w, mouseX, mouseY,
                    "gui.foxmodelloader.config.warn_repeated_animation_evaluation",
                    "gui.foxmodelloader.config.warn_repeated_animation_evaluation.desc",
                    safeBool(GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION::get),
                    () -> toggle(GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION::get,
                            GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION::set,
                            GeneralConfig.WARN_REPEATED_ANIMATION_EVALUATION::save));
        }
    }

    // ------------------------------------------------------------- config glue

    static boolean safeBool(Supplier<Boolean> value) {
        try {
            return Boolean.TRUE.equals(value.get());
        } catch (Exception exception) {
            return false;
        }
    }

    static int safeInt(Supplier<Integer> value) {
        try {
            Integer v = value.get();
            return v == null ? 0 : v;
        } catch (Exception exception) {
            return 0;
        }
    }

    static double safeDouble(Supplier<Double> value) {
        try {
            Double v = value.get();
            return v == null ? 0.0 : v;
        } catch (Exception exception) {
            return 0.0;
        }
    }

    private static void toggle(Supplier<Boolean> getter, Consumer<Boolean> setter, Runnable saver) {
        setter.accept(!safeBool(getter));
        saver.run();
    }

    private static void setDouble(Consumer<Double> setter, Runnable saver, int percent) {
        setter.accept(Math.max(0.0, Math.min(100.0, percent)));
        saver.run();
    }

    private static void stepInt(Supplier<Integer> getter, Consumer<Integer> setter, Runnable saver,
                                int delta, int min, int max) {
        setter.accept(Math.max(min, Math.min(max, safeInt(getter) + delta)));
        saver.run();
    }

    private static void stepLong(Supplier<Integer> getter, Consumer<Integer> setter, Runnable saver,
                                 long delta, long min, long max) {
        long next = Math.max(min, Math.min(max, safeInt(getter) + delta));
        setter.accept((int) next);
        saver.run();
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
