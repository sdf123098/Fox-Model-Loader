package com.micaftic.morpher.core.api.capability;

import net.minecraft.world.entity.Entity;

public final class CapabilityLifecycle {
    private CapabilityLifecycle() {}
    public static void revive(Entity entity) {
        if (entity != null) {
            entity.reviveCaps();
        }
    }
    public static void invalidate(Entity entity) {
        if (entity != null) {
            entity.invalidateCaps();
        }
    }
}
