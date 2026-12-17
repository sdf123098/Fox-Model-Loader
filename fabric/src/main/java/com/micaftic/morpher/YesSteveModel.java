package com.micaftic.morpher;

import com.micaftic.morpher.config.GeneralConfig;
import com.micaftic.morpher.config.ModSoundEvents;
import com.micaftic.morpher.config.ServerConfig;
import com.micaftic.morpher.event.YsmEventBootstrap;
import com.micaftic.morpher.util.obfuscate.Keep;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.micaftic.morpher.core.architectury.platform.Platform;
import com.micaftic.morpher.core.storage.ModelStoragePaths;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import com.micaftic.morpher.core.config.YsmTomlConfigSpec;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import com.micaftic.morpher.core.api.PlatformAPI;
import com.micaftic.morpher.core.api.config.ConfigRegistration;

import java.io.File;
import java.io.IOException;

/**
 * TODO:
 * 默认模型应该就在模组架加载的时候就预加载了
 * 其它模型统统都是进入世界后加载
 */
public class YesSteveModel {

    public static final String MOD_ID = "foxmodelloader";

    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private YesSteveModel() {
    }

    public static void init() {
        ModelStoragePaths.init(Platform.getConfigFolder().resolve(MOD_ID));
        LOGGER.info("Initializing Fox Model Loader: Revival, platform: " + PlatformAPI.getPlatformName());
        try {
            RuntimeAccelerationLoader.init();
        } catch (IOException e) {
            LOGGER.error("Failed to initialize native lib", e);
        }
        if (!RuntimeAccelerationLoader.isAvailable()) {
            LOGGER.error(getErrorMessage());
        } else {
            initConfig();
        }
        YsmEventBootstrap.register();
    }



    @SuppressWarnings({"deprecation", "removal"})
    private static void initConfig() {
        File oldConfig = Platform.getConfigFolder().resolve("foxmodelloader-common.toml").toFile();
        if (oldConfig.isFile()) {
            File file2 = Platform.getConfigFolder().resolve("foxmodelloader-client.toml").toFile();
            if (!file2.isFile()) {
                oldConfig.renameTo(file2);
            } else {
                oldConfig.delete();
            }
        }
        ConfigRegistration.register(MOD_ID, YsmTomlConfigSpec.Type.CLIENT, GeneralConfig.buildSpec());
        ConfigRegistration.register(MOD_ID, YsmTomlConfigSpec.Type.SERVER, ServerConfig.buildSpec());
        if (!PlatformAPI.isServer()) {
            ModSoundEvents.REGISTER.register();
        }
    }

    @Keep
    public static boolean isAvailable() {
        return RuntimeAccelerationLoader.isAvailable();
    }

    public static boolean isOnAndroid() {
        return RuntimeAccelerationLoader.isOnAndroid();
    }

    @Environment(EnvType.CLIENT)
    public static void sendUnavailableMessage() {
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer != null) {
            localPlayer.sendSystemMessage(getUnavailableComponent());
        }
    }

    public static Component getUnavailableComponent() {
        return RuntimeAccelerationLoader.getErrorComponent();
    }

    public static String getErrorMessage() {
        return RuntimeAccelerationLoader.getErrorMessage();
    }
}
