package com.micaftic.morpher.client.gui;

/**
 * Compatibility entry point for the former standalone fake-player manager.
 *
 * <p>The redesign merges fake-player appearance management into the main model workspace as a
 * first-level rail section, so this class only forwards to that tab. It stays in place because
 * third-party mods look it up by name.</p>
 */
public final class FakePlayerManagerScreen {
    private FakePlayerManagerScreen() {
    }

    public static void open() {
        ModernPlayerModelScreen.fakePlayers();
    }

    public static void openFromCrosshair() {
        open();
    }
}
