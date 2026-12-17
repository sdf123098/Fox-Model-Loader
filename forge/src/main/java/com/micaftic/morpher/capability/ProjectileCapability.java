package com.micaftic.morpher.capability;

import com.micaftic.morpher.client.entity.GeckoProjectileEntity;
import com.micaftic.morpher.molang.runtime.Int2FloatOpenHashMapStruct;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

@OnlyIn(Dist.CLIENT)
public class ProjectileCapability extends GeckoProjectileEntity {

    private static final ConcurrentMap<UUID, ProjectileCapability> STORE = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_CLEANUP_NANOS = new AtomicLong();

    public static Optional<ProjectileCapability> get(Entity entity) {
        if (!(entity instanceof Projectile projectile)) {
            return Optional.empty();
        }
        return get(projectile);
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

    public static Optional<ProjectileCapability> getIfPresent(Entity entity) {
        if (!(entity instanceof Projectile projectile) || STORE.isEmpty()) {
            return Optional.empty();
        }
        ProjectileCapability existing = STORE.get(projectile.getUUID());
        if (existing != null && existing.entity == projectile) {
            return Optional.of(existing);
        }
        return Optional.empty();
    }

    public static void clear() {
        STORE.clear();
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

    @Nullable
    private Int2FloatOpenHashMapStruct floatProperties;

    public ProjectileCapability(Projectile projectile) {
        super(projectile);
    }

    public void updateModelId(String str) {
        setModelId(str);
        markModelInitialized();
    }

    public void setFloatProperties(Int2FloatOpenHashMap int2FloatOpenHashMap) {
        if (int2FloatOpenHashMap != null) {
            this.floatProperties = new Int2FloatOpenHashMapStruct(int2FloatOpenHashMap);
        } else {
            this.floatProperties = null;
        }
    }

    @Override
    public void setupAnim(float seekTime, boolean isFirstPerson) {
        super.setupAnim(seekTime, isFirstPerson);
        getEvaluationContext().setRoamingProperties(this.floatProperties);
    }
}
