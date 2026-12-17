package com.micaftic.morpher.client.renderer.preview;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Bounded LRU pool of per-card GPU PIP renderers/textures.
 *
 * <p>Prevents cards of matching dimensions from sharing and overwriting the same
 * off-screen texture in a frame, while bounding entry count and total pixels.</p>
 */
public final class CardPreviewTexturePool<T extends AutoCloseable> {

    public static final int DEFAULT_MAX_ENTRIES = 96;
    public static final long DEFAULT_MAX_PIXELS = 8_388_608L;
    public static final int MAX_CARD_SIDE_PIXELS = 256;

    private static final class Entry<T> {
        T value;
        long pixels;
        long usedFrame;

        Entry(T value, long pixels, long usedFrame) {
            this.value = value;
            this.pixels = pixels;
            this.usedFrame = usedFrame;
        }
    }

    private final int maxEntries;
    private final long maxPixels;
    private final LinkedHashMap<String, Entry<T>> entries = new LinkedHashMap<>(64, 0.75f, true);
    private long totalPixels;
    private long frame = 1L;

    public CardPreviewTexturePool(int maxEntries, long maxPixels) {
        if (maxEntries <= 0) {
            throw new IllegalArgumentException("maxEntries must be > 0");
        }
        if (maxPixels <= 0L) {
            throw new IllegalArgumentException("maxPixels must be > 0");
        }
        this.maxEntries = maxEntries;
        this.maxPixels = maxPixels;
    }

    public static int clampedScale(int guiScale, int logicalWidth, int logicalHeight) {
        int maxLogical = Math.max(1, Math.max(logicalWidth, logicalHeight));
        int safeScale = Math.max(1, guiScale);
        while (safeScale > 1 && (long) maxLogical * safeScale > MAX_CARD_SIDE_PIXELS) {
            safeScale--;
        }
        return safeScale;
    }

    public void beginFrame() {
        this.frame++;
    }

    public long currentFrame() {
        return this.frame;
    }

    public T peek(String key) {
        if (key == null) {
            return null;
        }
        Entry<T> entry = this.entries.get(key);
        return entry == null ? null : entry.value;
    }

    public T get(String key) {
        if (key == null) {
            return null;
        }
        Entry<T> entry = this.entries.get(key);
        if (entry == null) {
            return null;
        }
        entry.usedFrame = this.frame;
        return entry.value;
    }

    public T acquire(String key, long pixels, Supplier<T> factory) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(factory, "factory");
        if (pixels <= 0L || pixels > this.maxPixels) {
            return null;
        }
        Entry<T> existing = this.entries.get(key);
        if (existing != null) {
            long delta = pixels - existing.pixels;
            if (delta > 0L && !evictUntil(delta, 0, key)) {
                return null;
            }
            existing.pixels = pixels;
            existing.usedFrame = this.frame;
            this.totalPixels += delta;
            return existing.value;
        }
        if (!evictUntil(pixels, 1, null)) {
            return null;
        }
        T created = factory.get();
        if (created == null) {
            return null;
        }
        this.entries.put(key, new Entry<>(created, pixels, this.frame));
        this.totalPixels += pixels;
        return created;
    }

    private boolean evictUntil(long neededPixels, int neededSlots, String protectedKey) {
        if (this.entries.size() + neededSlots <= this.maxEntries
                && this.totalPixels + neededPixels <= this.maxPixels) {
            return true;
        }
        Iterator<Map.Entry<String, Entry<T>>> it = this.entries.entrySet().iterator();
        while (it.hasNext() && (this.entries.size() + neededSlots > this.maxEntries
                || this.totalPixels + neededPixels > this.maxPixels)) {
            Map.Entry<String, Entry<T>> mapEntry = it.next();
            if (mapEntry.getKey().equals(protectedKey)) {
                continue;
            }
            Entry<T> entry = mapEntry.getValue();
            // Never close a texture that was already submitted/blitted in the current frame.
            if (entry.usedFrame == this.frame) {
                continue;
            }
            it.remove();
            this.totalPixels -= entry.pixels;
            closeQuietly(entry.value);
        }
        return this.entries.size() + neededSlots <= this.maxEntries
                && this.totalPixels + neededPixels <= this.maxPixels;
    }

    public int size() {
        return this.entries.size();
    }

    public long totalPixels() {
        return this.totalPixels;
    }

    public void clear() {
        Iterator<Entry<T>> it = this.entries.values().iterator();
        while (it.hasNext()) {
            closeQuietly(it.next().value);
            it.remove();
        }
        this.totalPixels = 0L;
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource == null) {
            return;
        }
        try {
            resource.close();
        } catch (Exception ignored) {
        }
    }
}
