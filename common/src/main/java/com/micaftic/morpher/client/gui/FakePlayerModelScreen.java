package com.micaftic.morpher.client.gui;

/**
 * Compatibility entry point for the former standalone fake-player model picker.
 *
 * <p>Fake-player appearance management is now a first-level section of the model workspace, so
 * this entry only navigates there. It stays because integrations resolve it by name.</p>
 */
public final class FakePlayerModelScreen {
    private FakePlayerModelScreen() {
    }

    public static void open() {
        ModernPlayerModelScreen.fakePlayers();
    }

    public static void openFromCrosshair() {
        open();
    }
}
