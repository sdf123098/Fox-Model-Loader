package com.micaftic.morpher.core.api.entity.fabric;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class EntityDataBridgeImpl {

    private static final Map<Entity, CompoundTag> PERSISTENT_DATA =
            Collections.synchronizedMap(new WeakHashMap<>());

    private EntityDataBridgeImpl() {
    }

    public static CompoundTag getPersistentData(Entity entity) {
        synchronized (PERSISTENT_DATA) {
            return PERSISTENT_DATA.computeIfAbsent(entity, k -> new CompoundTag());
        }
    }

    @Nullable
    public static CompoundTag getPersistentDataOrNull(Entity entity) {
        synchronized (PERSISTENT_DATA) {
            return PERSISTENT_DATA.get(entity);
        }
    }

    public static boolean shouldRiderSit(Entity vehicle) {
        return true;
    }
}
