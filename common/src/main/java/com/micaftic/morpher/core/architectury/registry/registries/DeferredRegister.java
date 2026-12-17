package com.micaftic.morpher.core.architectury.registry.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Local replacement for Architectury's DeferredRegister.
 */
public class DeferredRegister<T> {
    private final String modId;
    private final ResourceKey<Registry<T>> registryKey;
    private final List<Entry<T>> entries = new ArrayList<>();
    private boolean registered;

    private DeferredRegister(String modId, ResourceKey<Registry<T>> registryKey) {
        this.modId = modId;
        this.registryKey = registryKey;
    }

    public static <T> DeferredRegister<T> create(String modId, ResourceKey<Registry<T>> registryKey) {
        return new DeferredRegister<>(modId, registryKey);
    }

    public RegistrySupplier<T> register(String name, Supplier<T> supplier) {
        T value = supplier.get();
        entries.add(new Entry<>(name, value));
        return new RegistrySupplier<>(value);
    }

    @SuppressWarnings("unchecked")
    public void register() {
        if (registered) {
            return;
        }
        registered = true;
        Registry<T> registry = (Registry<T>) BuiltInRegistries.REGISTRY.get(registryKey.location());
        if (registry == null) {
            return;
        }
        for (Entry<T> entry : entries) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(modId, entry.name());
            if (!registry.containsKey(id)) {
                Registry.register(registry, id, entry.value());
            }
        }
    }

    private record Entry<T>(String name, T value) {
    }
}
