package com.micaftic.morpher.capability.fabric;

import com.micaftic.morpher.capability.VehicleCapability;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;

import java.util.Optional;
import com.micaftic.morpher.capability.fabric.client.VehicleCapabilityClientStore;

public final class VehicleCapabilityImpl {

    private VehicleCapabilityImpl() {
    }

    private static final boolean IS_CLIENT = FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;

    public static Optional<VehicleCapability> get(Entity entity) {
        if (!IS_CLIENT || entity == null || !entity.level().isClientSide()) {
            return Optional.empty();
        }
        return VehicleCapabilityClientStore.get(entity);
    }

    public static Optional<VehicleCapability> getIfPresent(Entity entity) {
        if (!IS_CLIENT || entity == null || !entity.level().isClientSide()) {
            return Optional.empty();
        }
        return VehicleCapabilityClientStore.getIfPresent(entity);
    }
}
