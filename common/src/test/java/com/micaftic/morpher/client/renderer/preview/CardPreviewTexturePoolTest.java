package com.micaftic.morpher.client.renderer.preview;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CardPreviewTexturePoolTest {

    private static final class FakeTexture implements AutoCloseable {
        boolean closed;

        @Override
        public void close() {
            this.closed = true;
        }
    }

    @Test
    void allCardsRetainDedicatedTextureAcrossFrames() {
        var pool = new CardPreviewTexturePool<FakeTexture>(96, 8_388_608L);
        FakeTexture[] textures = new FakeTexture[27];
        pool.beginFrame();
        for (int i = 0; i < textures.length; i++) {
            textures[i] = pool.acquire("card:" + i, 200L * 300, FakeTexture::new);
            assertNotNull(textures[i]);
        }
        for (int frame = 0; frame < 120; frame++) {
            pool.beginFrame();
            for (int i = 0; i < textures.length; i++) {
                assertSame(textures[i], pool.get("card:" + i));
                assertFalse(textures[i].closed);
            }
        }
        pool.clear();
        for (FakeTexture texture : textures) {
            assertTrue(texture.closed);
        }
    }

    @Test
    void evictionNeverClosesTextureAlreadySubmittedInCurrentFrame() {
        var pool = new CardPreviewTexturePool<FakeTexture>(2, 20);
        pool.beginFrame();
        FakeTexture first = pool.acquire("first", 10, FakeTexture::new);
        FakeTexture second = pool.acquire("second", 10, FakeTexture::new);
        assertNull(pool.acquire("third", 10, FakeTexture::new));
        assertFalse(first.closed);
        assertFalse(second.closed);

        pool.beginFrame();
        assertSame(second, pool.get("second"));
        assertNotNull(pool.acquire("third", 10, FakeTexture::new));
        assertTrue(first.closed);
        assertFalse(second.closed);
    }

    @Test
    void pixelBudgetAndScaleClampingBoundMemory() {
        var pool = new CardPreviewTexturePool<FakeTexture>(96, 20);
        pool.beginFrame();
        assertNull(pool.acquire("oversize", 21, FakeTexture::new));
        assertNotNull(pool.acquire("one", 15, FakeTexture::new));
        assertNull(pool.acquire("two", 6, FakeTexture::new));
        pool.beginFrame();
        assertNotNull(pool.acquire("two", 6, FakeTexture::new));
        assertNull(pool.peek("one"));

        assertEquals(2, CardPreviewTexturePool.clampedScale(4, 120, 120));
        assertEquals(1, CardPreviewTexturePool.clampedScale(4, 260, 180));
        assertEquals(3, CardPreviewTexturePool.clampedScale(3, 64, 80));
    }
}
