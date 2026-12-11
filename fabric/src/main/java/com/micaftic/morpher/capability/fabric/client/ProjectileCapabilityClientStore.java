package com.micaftic.morpher.capability.fabric.client;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.capability.ProjectileCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

public final class ProjectileCapabilityClientStore {

    private static final ConcurrentMap<UUID, ProjectileCapability> STORE = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_CLEANUP_NANOS = new AtomicLong();

    private ProjectileCapabilityClientStore() {
    }

    public static Optional<ProjectileCapability> get(Projectile projectile) {
        if (projectile == null) {
            return Optional.empty();
        }
        evictStaleEntriesIfNeeded();
        UUID uuid = projectile.getUUID();
        ProjectileCapability existing = STORE.get(uuid);
        if (existing != null && existing.entity == projectile) {
            return Optional.of(existing);
        }
        ProjectileCapability fresh = new ProjectileCapability(projectile);
        STORE.put(uuid, fresh);
        return Optional.of(fresh);
    }

    public static Optional<ProjectileCapability> getIfPresent(Projectile projectile) {
        if (projectile == null || STORE.isEmpty()) {
            return Optional.empty();
        }
        ProjectileCapability existing = STORE.get(projectile.getUUID());
        if (existing != null && existing.entity == projectile) {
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
            YesSteveModel.LOGGER.info("[SM][Lifecycle] event=capabilityClientStoreClear store=projectile reason={} size={}", reason, size);
        }
    }
}
