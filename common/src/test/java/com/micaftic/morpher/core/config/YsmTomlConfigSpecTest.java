package com.micaftic.morpher.core.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YsmTomlConfigSpecTest {

    enum SampleMode {
        AUTO,
        CARDS,
        LIST
    }

    @Test
    void readsLegacyTomlPreservesValidValuesAndResetsInvalid(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("foxmodelloader-client.toml");
        Files.writeString(file, """
                [general]
                DisableSelfModel = true
                SoundVolume = 42.5
                ModelPickerStyle = "CARDS"
                AudioCacheMaxBytes = 999999999

                [extra_player_render]
                PlayerPosX = 120
                """, StandardCharsets.UTF_8);

        YsmTomlConfigSpec.Builder builder = new YsmTomlConfigSpec.Builder();
        builder.push("general");
        builder.comment("Prevents rendering of self player's model");
        YsmTomlConfigSpec.BooleanValue disableSelf = builder.define("DisableSelfModel", false);
        YsmTomlConfigSpec.DoubleValue soundVolume = builder.defineInRange("SoundVolume", 100.0d, 0.0d, 100.0d);
        YsmTomlConfigSpec.EnumValue<SampleMode> pickerStyle = builder.defineEnum("ModelPickerStyle", SampleMode.AUTO);
        YsmTomlConfigSpec.IntValue audioCache = builder.defineInRange("AudioCacheMaxBytes", 64 * 1024 * 1024, 0, 512 * 1024 * 1024);
        YsmTomlConfigSpec.BooleanValue lazyLoading = builder.define("LazyModelLoading", true);
        builder.pop();
        builder.push("extra_player_render");
        YsmTomlConfigSpec.IntValue posX = builder.defineInRange("PlayerPosX", 10, 0, Integer.MAX_VALUE);
        builder.pop();

        YsmTomlConfigSpec spec = builder.build();
        assertFalse(disableSelf.get());

        spec.loadAndSync(file);

        assertTrue(disableSelf.get());
        assertEquals(42.5d, soundVolume.get(), 1e-6);
        assertEquals(SampleMode.CARDS, pickerStyle.get());
        assertEquals(64 * 1024 * 1024, audioCache.get());
        assertTrue(lazyLoading.get());
        assertEquals(120, posX.get());

        disableSelf.set(false);
        pickerStyle.set(SampleMode.LIST);
        disableSelf.save();
        pickerStyle.save();

        String saved = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(saved.contains("DisableSelfModel = false"));
        assertTrue(saved.contains("ModelPickerStyle = \"LIST\""));
        assertTrue(saved.contains("LazyModelLoading = true"));
        assertTrue(saved.contains("Prevents rendering of self player's model"));
    }

    @Test
    void supportsStringAndStringListValues(@TempDir Path tempDir) {
        Path file = tempDir.resolve("foxmodelloader-server.toml");
        YsmTomlConfigSpec.Builder builder = new YsmTomlConfigSpec.Builder();
        YsmTomlConfigSpec.ConfigValue<String> defaultModel = builder.define("DefaultModelId", "default");
        YsmTomlConfigSpec.ConfigValue<List<String>> hidden = builder.define("ClientNotDisplayModels", List.of("a", "b"));
        YsmTomlConfigSpec spec = builder.build();

        spec.loadAndSync(file);
        assertEquals("default", defaultModel.get());
        assertEquals(List.of("a", "b"), hidden.get());

        defaultModel.set("custom_fox");
        defaultModel.save();

        YsmTomlConfigSpec.Builder reloadBuilder = new YsmTomlConfigSpec.Builder();
        YsmTomlConfigSpec.ConfigValue<String> reloadedModel = reloadBuilder.define("DefaultModelId", "default");
        YsmTomlConfigSpec.ConfigValue<List<String>> reloadedHidden = reloadBuilder.define("ClientNotDisplayModels", List.of());
        reloadBuilder.build().loadAndSync(file);

        assertEquals("custom_fox", reloadedModel.get());
        assertEquals(List.of("a", "b"), reloadedHidden.get());
    }
}
