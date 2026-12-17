package com.micaftic.morpher.capability;

import com.micaftic.morpher.client.entity.GeckoVehicleEntity;
import com.micaftic.morpher.molang.runtime.Int2FloatOpenHashMapStruct;
import it.unimi.dsi.fastutil.ints.Int2FloatMap;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

@OnlyIn(Dist.CLIENT)
public class VehicleCapability extends GeckoVehicleEntity {

    private static final ConcurrentMap<UUID, VehicleCapability> STORE = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_CLEANUP_NANOS = new AtomicLong();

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

    public VehicleCapability(Entity entity) {
        super(entity);
    }

    public void setOwnerModelId(String str) {
        setModelId(str);
        markModelInitialized();
    }

    public void setFloatMap(@NotNull Int2FloatOpenHashMap int2FloatOpenHashMap) {
        this.floatProperties = new Int2FloatOpenHashMapStruct(int2FloatOpenHashMap);
    }

    public void updateFloatMap(@NotNull Int2FloatMap int2FloatMap) {
        if (this.floatProperties == null) {
            this.floatProperties = new Int2FloatOpenHashMapStruct(new Int2FloatOpenHashMap());
        }
        this.floatProperties.merge(int2FloatMap);
    }

    @Override
    public void setupAnim(float seekTime, boolean isFirstPerson) {
        super.setupAnim(seekTime, isFirstPerson);
        getEvaluationContext().setRoamingProperties(this.floatProperties);
    }
}
