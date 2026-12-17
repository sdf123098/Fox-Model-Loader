package com.micaftic.morpher.core.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Lightweight TOML config spec backed by NightConfig, compatible with legacy
 * {@code foxmodelloader-*.toml} keys, sections, comments, and value types without requiring
 * Forge Config API Port.
 */
public final class YsmTomlConfigSpec {

    private static final Logger LOGGER = LogManager.getLogger("foxmodelloader");

    public enum Type {
        CLIENT,
        COMMON,
        SERVER
    }

    private final List<ConfigValue<?>> entries;
    private final Object lock = new Object();
    private volatile CommentedFileConfig fileConfig;

    private YsmTomlConfigSpec(List<ConfigValue<?>> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<ConfigValue<?>> entries() {
        return entries;
    }

    public void loadAndSync(Path file) {
        Objects.requireNonNull(file, "file");
        synchronized (lock) {
            try {
                Path parent = file.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
            } catch (IOException e) {
                LOGGER.warn("Failed to create config directory for {}", file, e);
                return;
            }

            boolean existed = Files.isRegularFile(file);
            CommentedFileConfig cfg = CommentedFileConfig.builder(file, TomlFormat.instance())
                    .sync()
                    .preserveInsertionOrder()
                    .writingMode(WritingMode.REPLACE)
                    .build();

            if (existed) {
                try {
                    cfg.load();
                } catch (RuntimeException e) {
                    LOGGER.warn("Corrupted TOML config {}, resetting invalid entries to defaults", file, e);
                    cfg.clear();
                    existed = false;
                }
            }

            boolean dirty = !existed;
            for (ConfigValue<?> entry : entries) {
                if (entry.syncFromConfig(cfg)) {
                    dirty = true;
                }
            }

            this.fileConfig = cfg;
            if (dirty) {
                try {
                    cfg.save();
                } catch (RuntimeException e) {
                    LOGGER.warn("Failed to save config {}", file, e);
                }
            }
        }
    }

    private void persistEntry(ConfigValue<?> entry) {
        synchronized (lock) {
            CommentedFileConfig cfg = this.fileConfig;
            if (cfg == null) {
                return;
            }
            cfg.set(entry.path, entry.toTomlValue());
            if (entry.comment != null && !entry.comment.isBlank() && cfg.getComment(entry.path) == null) {
                cfg.setComment(entry.path, entry.comment);
            }
            cfg.save();
        }
    }

    private void updateInMemoryFileConfig(ConfigValue<?> entry) {
        synchronized (lock) {
            CommentedFileConfig cfg = this.fileConfig;
            if (cfg != null) {
                cfg.set(entry.path, entry.toTomlValue());
            }
        }
    }

    public static final class Builder {
        private final Deque<String> sectionStack = new ArrayDeque<>();
        private final List<String> pendingComments = new ArrayList<>();
        private final List<ConfigValue<?>> entries = new ArrayList<>();

        public Builder push(String path) {
            if (path != null && !path.isBlank()) {
                for (String segment : path.split("\\.")) {
                    if (!segment.isEmpty()) {
                        sectionStack.addLast(segment);
                    }
                }
            }
            return this;
        }

        public Builder pop() {
            if (!sectionStack.isEmpty()) {
                sectionStack.removeLast();
            }
            return this;
        }

        public Builder comment(String... lines) {
            if (lines != null) {
                for (String line : lines) {
                    if (line != null) {
                        pendingComments.add(line);
                    }
                }
            }
            return this;
        }

        public BooleanValue define(String key, boolean defaultValue) {
            BooleanValue v = new BooleanValue(buildPath(key), consumeComment(), defaultValue);
            entries.add(v);
            return v;
        }

        public IntValue defineInRange(String key, int defaultValue, int min, int max) {
            IntValue v = new IntValue(buildPath(key), consumeComment(), defaultValue, min, max);
            entries.add(v);
            return v;
        }

        public DoubleValue defineInRange(String key, double defaultValue, double min, double max) {
            DoubleValue v = new DoubleValue(buildPath(key), consumeComment(), defaultValue, min, max);
            entries.add(v);
            return v;
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String key, E defaultValue) {
            EnumValue<E> v = new EnumValue<>(buildPath(key), consumeComment(), defaultValue);
            entries.add(v);
            return v;
        }

        public <T> ConfigValue<T> define(String key, T defaultValue) {
            ConfigValue<T> v = new ConfigValue<>(buildPath(key), consumeComment(), defaultValue);
            entries.add(v);
            return v;
        }

        public YsmTomlConfigSpec build() {
            YsmTomlConfigSpec spec = new YsmTomlConfigSpec(entries);
            for (ConfigValue<?> entry : spec.entries) {
                entry.attachSpec(spec);
            }
            return spec;
        }

        private List<String> buildPath(String key) {
            List<String> path = new ArrayList<>(sectionStack.size() + 1);
            path.addAll(sectionStack);
            path.add(key);
            return Collections.unmodifiableList(path);
        }

        private String consumeComment() {
            if (pendingComments.isEmpty()) {
                return null;
            }
            String joined = String.join("\n", pendingComments);
            pendingComments.clear();
            return joined;
        }
    }

    public static class ConfigValue<T> implements Supplier<T> {
        protected final List<String> path;
        protected final String comment;
        protected final T defaultValue;
        protected volatile T value;
        private volatile YsmTomlConfigSpec spec;

        protected ConfigValue(List<String> path, String comment, T defaultValue) {
            this.path = path;
            this.comment = comment;
            this.defaultValue = copyIfList(defaultValue);
            this.value = copyIfList(defaultValue);
        }

        void attachSpec(YsmTomlConfigSpec spec) {
            this.spec = spec;
        }

        @Override
        public T get() {
            return value;
        }

        public T getDefault() {
            return copyIfList(defaultValue);
        }

        public void set(T value) {
            T normalized = normalizeSet(value);
            this.value = normalized;
            YsmTomlConfigSpec owner = this.spec;
            if (owner != null) {
                owner.updateInMemoryFileConfig(this);
            }
        }

        public void save() {
            YsmTomlConfigSpec owner = this.spec;
            if (owner != null) {
                owner.persistEntry(this);
            }
        }

        protected T normalizeSet(T candidate) {
            if (candidate == null) {
                return copyIfList(defaultValue);
            }
            return copyIfList(candidate);
        }

        protected Object toTomlValue() {
            return copyIfList(value);
        }

        @SuppressWarnings("unchecked")
        protected T parseRaw(Object raw) {
            if (raw == null) {
                return null;
            }
            if (defaultValue instanceof String) {
                return raw instanceof String s ? (T) s : null;
            }
            if (defaultValue instanceof List<?>) {
                if (raw instanceof List<?> list) {
                    List<String> out = new ArrayList<>(list.size());
                    for (Object item : list) {
                        if (item != null) {
                            out.add(String.valueOf(item));
                        }
                    }
                    return (T) out;
                }
                return null;
            }
            if (defaultValue != null && defaultValue.getClass().isInstance(raw)) {
                return (T) raw;
            }
            return null;
        }

        boolean syncFromConfig(CommentedFileConfig cfg) {
            boolean dirty = false;
            Object raw = cfg.contains(path) ? cfg.get(path) : null;
            T parsed = parseRaw(raw);
            if (parsed != null) {
                this.value = parsed;
            } else {
                this.value = copyIfList(defaultValue);
                cfg.set(path, toTomlValue());
                dirty = true;
            }
            if (comment != null && !comment.isBlank()) {
                String existing = cfg.getComment(path);
                if (existing == null || existing.isBlank()) {
                    cfg.setComment(path, comment);
                    dirty = true;
                }
            }
            return dirty;
        }

        @SuppressWarnings("unchecked")
        private static <T> T copyIfList(T val) {
            if (val instanceof List<?> list) {
                return (T) new ArrayList<>(list);
            }
            return val;
        }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        private BooleanValue(List<String> path, String comment, boolean defaultValue) {
            super(path, comment, defaultValue);
        }

        @Override
        protected Boolean parseRaw(Object raw) {
            return raw instanceof Boolean b ? b : null;
        }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        private final int min;
        private final int max;

        private IntValue(List<String> path, String comment, int defaultValue, int min, int max) {
            super(path, comment, defaultValue);
            this.min = min;
            this.max = max;
        }

        @Override
        protected Integer normalizeSet(Integer candidate) {
            int val = candidate == null ? defaultValue : candidate;
            return Math.max(min, Math.min(max, val));
        }

        @Override
        protected Integer parseRaw(Object raw) {
            if (raw instanceof Number n) {
                long v = n.longValue();
                if (v >= min && v <= max) {
                    return (int) v;
                }
            }
            return null;
        }
    }

    public static final class DoubleValue extends ConfigValue<Double> {
        private final double min;
        private final double max;

        private DoubleValue(List<String> path, String comment, double defaultValue, double min, double max) {
            super(path, comment, defaultValue);
            this.min = min;
            this.max = max;
        }

        @Override
        protected Double normalizeSet(Double candidate) {
            double val = candidate == null || Double.isNaN(candidate) ? defaultValue : candidate;
            return Math.max(min, Math.min(max, val));
        }

        @Override
        protected Double parseRaw(Object raw) {
            if (raw instanceof Number n) {
                double v = n.doubleValue();
                if (!Double.isNaN(v) && v >= min && v <= max) {
                    return v;
                }
            }
            return null;
        }
    }

    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        private final Class<E> enumClass;

        private EnumValue(List<String> path, String comment, E defaultValue) {
            super(path, comment, Objects.requireNonNull(defaultValue, "defaultValue"));
            this.enumClass = defaultValue.getDeclaringClass();
        }

        @Override
        protected Object toTomlValue() {
            E current = get();
            return (current != null ? current : defaultValue).name();
        }

        @Override
        protected E parseRaw(Object raw) {
            if (enumClass.isInstance(raw)) {
                return enumClass.cast(raw);
            }
            if (raw instanceof String s) {
                String trimmed = s.trim();
                for (E constant : enumClass.getEnumConstants()) {
                    if (constant.name().equalsIgnoreCase(trimmed)) {
                        return constant;
                    }
                }
                try {
                    return Enum.valueOf(enumClass, trimmed.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
            return null;
        }
    }
}
