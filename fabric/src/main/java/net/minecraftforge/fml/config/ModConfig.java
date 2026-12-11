package net.minecraftforge.fml.config;

/**
 * Fabric-side shim for the legacy Forge/NeoForge config type enum.
 *
 * <p>forgeconfigapiport v6 (Minecraft 26.4) renamed the config types:
 * {@code COMMON} became {@code LOCAL} and {@code SERVER} became {@code SYNCED}.
 * Keeping this shim lets the shared/loader code use one vocabulary; the real
 * enum is resolved by name in {@code ConfigRegistrationImpl}.</p>
 */
public final class ModConfig {
    private ModConfig() {
    }

    public enum Type {
        CLIENT,
        LOCAL,
        SYNCED
    }
}
