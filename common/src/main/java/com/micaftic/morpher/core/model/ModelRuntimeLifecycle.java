package com.micaftic.morpher.core.model;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Separates {@link ModelDescriptor} metadata tracking from heavy {@link ModelRuntime} lifecycle
 * inside {@link ModelRegistry}.
 */
public final class ModelRuntimeLifecycle {
    private final ModelRegistry registry;
    private final ConcurrentHashMap<ModelRef, ModelDescriptor> descriptors = new ConcurrentHashMap<>();

    public ModelRuntimeLifecycle() {
        this(new ModelRegistry());
    }

    public ModelRuntimeLifecycle(ModelRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public ModelRegistry registry() {
        return registry;
    }

    public void registerDescriptor(ModelDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        descriptors.put(descriptor.ref(), descriptor);
    }

    @Nullable
    public ModelDescriptor descriptor(ModelRef ref) {
        return descriptors.get(ref);
    }

    public Map<ModelRef, ModelDescriptor> descriptorSnapshot() {
        return Map.copyOf(descriptors);
    }

    public void bindOrReplace(ModelDescriptor descriptor, ModelRuntime runtime) {
        Objects.requireNonNull(descriptor, "descriptor");
        Objects.requireNonNull(runtime, "runtime");
        descriptors.put(descriptor.ref(), descriptor);
        registry.replace(descriptor.ref(), runtime);
    }

    @Nullable
    public ModelLease acquireLease(ModelRef ref) {
        return registry.lease(ref);
    }

    public boolean evictIfUnleased(ModelRef ref) {
        return registry.evict(ref);
    }

    public void closeAll() {
        registry.closeAll();
        descriptors.clear();
    }

    /** Idempotent {@link ModelRuntime} adapter around an {@link AutoCloseable} host assembly. */
    public static final class ManagedRuntime implements ModelRuntime {
        private final ModelRef ref;
        private final AutoCloseable resource;
        private final AtomicBoolean closed = new AtomicBoolean(false);

        public ManagedRuntime(ModelRef ref, AutoCloseable resource) {
            this.ref = Objects.requireNonNull(ref, "ref");
            this.resource = Objects.requireNonNull(resource, "resource");
        }

        @Override
        public ModelRef ref() {
            return ref;
        }

        @Override
        public boolean isLoaded() {
            return !closed.get();
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                try {
                    resource.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
