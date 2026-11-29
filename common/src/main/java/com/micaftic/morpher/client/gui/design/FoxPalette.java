package com.micaftic.morpher.client.gui.design;

/**
 * Colour tokens for the Fox interface.
 *
 * <p>The palette follows the 2026-10-20 UI boards: a near-black translucent shell over the
 * blurred world, three text weights and one accent. The design boards used a warm red accent;
 * the shipped interface uses the same value with a pink accent instead, so every accent use
 * (active navigation, selection outline, primary action, focus ring) reads from here.</p>
 */
public final class FoxPalette {
    private FoxPalette() {
    }

    /** Full-screen scrim drawn over the world before the shell. */
    public static final int BACKDROP = 0x30000000;
    /** Shell fill: #171717 at 72% over the blurred world. */
    public static final int FRAME = 0xB8171717;
    /** Shell fill used where the world must not show through (floating panels). */
    public static final int FRAME_DENSE = 0xC7171717;
    /** Floating panel frame (24px inset boards). */
    public static final int PANEL = 0xC7171717;
    /** Modal card fill. */
    public static final int MODAL = 0xF5222222;

    /** Rail / surface steps: 3.5%, 4.5%, 5.5%, 7.5% white. */
    public static final int SURFACE_1 = 0x09F4F4F4;
    public static final int SURFACE_2 = 0x0CF4F4F4;
    public static final int SURFACE_3 = 0x0EF4F4F4;
    public static final int SURFACE_4 = 0x13F4F4F4;
    public static final int SURFACE_5 = 0x1FF4F4F4;

    /** Hover wash. */
    public static final int HOVER = 0x1AF4F4F4;
    /** Pressed / selected wash. */
    public static final int PRESSED = 0x24F4F4F4;

    public static final int TEXT = 0xFFF4F4F4;
    public static final int TEXT_SOFT = 0xFFB1B1B1;
    public static final int TEXT_FAINT = 0xFF868686;

    /** Accent (pink). */
    public static final int ACCENT = 0xFFFF6FA8;
    public static final int ACCENT_HOVER = 0xFFFF8CBC;
    public static final int ACCENT_PRESSED = 0xFFE05C93;
    /** 12% accent wash for selected rows. */
    public static final int ACCENT_WASH = 0x1FFF6FA8;
    /** 55% accent for hairlines. */
    public static final int ACCENT_LINE = 0x8CFF6FA8;

    public static final int DANGER = 0xFFFF5F6D;
    public static final int DIVIDER = 0x14F4F4F4;
    public static final int OUTLINE = 0x1AF4F4F4;

    /** Text colour for content drawn on top of an accent fill. */
    public static final int ON_ACCENT = 0xFF2A0A14;

    public static int alpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
