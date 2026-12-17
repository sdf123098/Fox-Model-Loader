package com.micaftic.morpher.forge.capability;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.capability.*;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;

public final class ForgeCapabilities {
    public static final Capability<AuthModelsCapability> AUTH_MODELS = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<StarModelsCapability> STAR_MODELS = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<ModelInfoCapability> MODEL_INFO = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<ProjectileModelCapability> PROJECTILE_MODEL = CapabilityManager.get(new CapabilityToken<>() {});
    public static final Capability<VehicleModelCapability> VEHICLE_MODEL = CapabilityManager.get(new CapabilityToken<>() {});

    private static final ResourceLocation AUTH_MODELS_ID = new ResourceLocation(YesSteveModel.MOD_ID, "auth_models");
    private static final ResourceLocation STAR_MODELS_ID = new ResourceLocation(YesSteveModel.MOD_ID, "star_models");
    private static final ResourceLocation MODEL_INFO_ID = new ResourceLocation(YesSteveModel.MOD_ID, "model_info");
    private static final ResourceLocation PROJECTILE_MODEL_ID = new ResourceLocation(YesSteveModel.MOD_ID, "projectile_model");
    private static final ResourceLocation VEHICLE_MODEL_ID = new ResourceLocation(YesSteveModel.MOD_ID, "vehicle_model");

    private ForgeCapabilities() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(ForgeCapabilities::onRegisterCapabilities);
        MinecraftForge.EVENT_BUS.addGenericListener(Entity.class, ForgeCapabilities::onAttachCapabilities);
    }

    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(AuthModelsCapability.class);
        event.register(StarModelsCapability.class);
        event.register(ModelInfoCapability.class);
        event.register(ProjectileModelCapability.class);
        event.register(VehicleModelCapability.class);
    }

    private static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        Entity entity = event.getObject();
        if (entity instanceof Player) {
            event.addCapability(AUTH_MODELS_ID, new ListProvider<>(AUTH_MODELS, AuthModelsCapability::new,
                    AuthModelsCapability::serializeNBT, (c, tag) -> c.deserializeNBT(tag)));
            event.addCapability(STAR_MODELS_ID, new ListProvider<>(STAR_MODELS, StarModelsCapability::new,
                    StarModelsCapability::serializeNBT, (c, tag) -> c.deserializeNBT(tag)));
            event.addCapability(MODEL_INFO_ID, new CompoundProvider<>(MODEL_INFO, ModelInfoCapability::new,
                    ModelInfoCapability::serializeNBT, ModelInfoCapability::deserializeNBT));
        }
        if (entity instanceof Projectile) {
            event.addCapability(PROJECTILE_MODEL_ID, new CompoundProvider<>(PROJECTILE_MODEL, ProjectileModelCapability::new,
                    ProjectileModelCapability::serializeNBT, ProjectileModelCapability::deserializeNBT));
        }
        event.addCapability(VEHICLE_MODEL_ID, new LazyVehicleProvider());
    }

    public static Optional<AuthModelsCapability> getAuthModels(Player p) {
        return p == null ? Optional.empty() : p.getCapability(AUTH_MODELS).resolve();
    }

    public static Optional<StarModelsCapability> getStarModels(Player p) {
        return p == null ? Optional.empty() : p.getCapability(STAR_MODELS).resolve();
    }

    public static Optional<ModelInfoCapability> getModelInfo(Player p) {
        return p == null ? Optional.empty() : p.getCapability(MODEL_INFO).resolve();
    }

    public static Optional<ProjectileModelCapability> getProjectileModel(Entity e) {
        return e == null ? Optional.empty() : e.getCapability(PROJECTILE_MODEL).resolve();
    }

    public static Optional<VehicleModelCapability> getVehicleModel(Entity e) {
        return e == null ? Optional.empty() : e.getCapability(VEHICLE_MODEL).resolve();
    }

    public static Optional<VehicleModelCapability> getVehicleModelIfPresent(Entity e) {
        return e == null ? Optional.empty() : e.getCapability(VEHICLE_MODEL).resolve().filter(VehicleModelCapability::isInitialized);
    }

    @FunctionalInterface
    private interface Serializer<T, N extends Tag> {
        N write(T cap);
    }

    @FunctionalInterface
    private interface Deserializer<T, N extends Tag> {
        void read(T cap, N tag);
    }

    private static final class ListProvider<T> implements ICapabilitySerializable<ListTag> {
        private final Capability<T> capability;
        private final T instance;
        private final LazyOptional<T> lazy;
        private final Serializer<T, ListTag> serializer;
        private final Deserializer<T, ListTag> deserializer;

        ListProvider(Capability<T> capability, Supplier<T> factory,
                     Serializer<T, ListTag> serializer, Deserializer<T, ListTag> deserializer) {
            this.capability = capability;
            this.instance = factory.get();
            this.lazy = LazyOptional.of(() -> this.instance);
            this.serializer = serializer;
            this.deserializer = deserializer;
        }

        @Override
        public @NotNull <C> LazyOptional<C> getCapability(@NotNull Capability<C> cap, @Nullable Direction side) {
            return capability.orEmpty(cap, lazy);
        }

        @Override
        public ListTag serializeNBT() {
            return serializer.write(instance);
        }

        @Override
        public void deserializeNBT(ListTag nbt) {
            deserializer.read(instance, nbt);
        }
    }

    private static final class CompoundProvider<T> implements ICapabilitySerializable<CompoundTag> {
        private final Capability<T> capability;
        private final T instance;
        private final LazyOptional<T> lazy;
        private final Serializer<T, CompoundTag> serializer;
        private final Deserializer<T, CompoundTag> deserializer;

        CompoundProvider(Capability<T> capability, Supplier<T> factory,
                         Serializer<T, CompoundTag> serializer, Deserializer<T, CompoundTag> deserializer) {
            this.capability = capability;
            this.instance = factory.get();
            this.lazy = LazyOptional.of(() -> this.instance);
            this.serializer = serializer;
            this.deserializer = deserializer;
        }

        @Override
        public @NotNull <C> LazyOptional<C> getCapability(@NotNull Capability<C> cap, @Nullable Direction side) {
            return capability.orEmpty(cap, lazy);
        }

        @Override
        public CompoundTag serializeNBT() {
            return serializer.write(instance);
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            deserializer.read(instance, nbt);
        }
    }

    private static final class LazyVehicleProvider implements ICapabilitySerializable<CompoundTag> {
        private VehicleModelCapability instance;
        private final LazyOptional<VehicleModelCapability> lazy = LazyOptional.of(this::getOrCreate);

        private VehicleModelCapability getOrCreate() {
            if (instance == null) {
                instance = new VehicleModelCapability();
            }
            return instance;
        }

        @Override
        public @NotNull <C> LazyOptional<C> getCapability(@NotNull Capability<C> cap, @Nullable Direction side) {
            return VEHICLE_MODEL.orEmpty(cap, lazy);
        }

        @Override
        public CompoundTag serializeNBT() {
            if (instance == null || !instance.isInitialized()) {
                return new CompoundTag();
            }
            return instance.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            if (nbt != null && !nbt.isEmpty()) {
                getOrCreate().deserializeNBT(nbt);
            }
        }
    }
}
