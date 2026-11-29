package com.micaftic.morpher.capability.fabric.client;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.capability.VehicleCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

public final class VehicleCapabilityClientStore {

    private static final ConcurrentMap<UUID, VehicleCapability> STORE = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_CLEANUP_NANOS = new AtomicLong();

    private VehicleCapabilityClientStore() {
    }

    public static Optional<VehicleCapability> get(Entity entity) {
        if (entity == null) {
            return Optional.empty();
        }
        evictStaleEntriesIfNeeded();
        UUID uuid = entity.getUUID();
        VehicleCapability existing = STORE.get(uuid);
        if (existing != null && existing.entity == entity) {
            return Optional.of(existing);
        }
        VehicleCapability fresh = new VehicleCapability(entity);
        STORE.put(uuid, fresh);
        return Optional.of(fresh);
    }

    public static Optional<VehicleCapability> getIfPresent(Entity entity) {
        if (entity == null || STORE.isEmpty()) {
            return Optional.empty();
        }
        VehicleCapability existing = STORE.get(entity.getUUID());
        if (existing != null && existing.entity == entity) {
            return Optional.of(existing);
        }
        return Optional.empty();
    }

    private static void evictStaleEntriesIfNeeded() {
        if (STORE.size() <= 256) {
            return;
        }
        long now = System.nanoTime();
        long prev = LAST_CLEANUP_NANOS.get();
        if (now - prev <= 1_000_000_000L || !LAST_CLEANUP_NANOS.compareAndSet(prev, now)) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            STORE.values().removeIf(cap -> cap.entity == null || level.getEntity(cap.entity.getId()) != cap.entity);
        }
    }

    public static void clear() {
        clear("manual");
    }

    public static void clear(String reason) {
        int size = STORE.size();
        STORE.clear();
        if (size > 0) {
            YesSteveModel.LOGGER.info("[SM][Lifecycle] event=capabilityClientStoreClear store=vehicle reason={} size={}", reason, size);
        }
    }
}
