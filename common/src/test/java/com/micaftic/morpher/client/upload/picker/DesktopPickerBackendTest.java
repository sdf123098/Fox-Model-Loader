package com.micaftic.morpher.client.upload.picker;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DesktopPickerBackendTest {
    @Test
    void parsesSingleWin32Selection() {
        char[] buf = "C:\\models\\fox.ysm\0\0".toCharArray();
        List<Path> paths = DesktopPickerBackend.parseWin32FileBuffer(buf);
        assertEquals(List.of(Path.of("C:\\models\\fox.ysm")), paths);
    }

    @Test
    void parsesMultiWin32SelectionWithDirectoryPrefix() {
        char[] buf = "C:\\models\0fox.ysm\0cat.mxc\0bundle.zip\0\0".toCharArray();
        List<Path> paths = DesktopPickerBackend.parseWin32FileBuffer(buf);
        assertEquals(
                List.of(
                        Path.of("C:\\models").resolve("fox.ysm"),
                        Path.of("C:\\models").resolve("cat.mxc"),
                        Path.of("C:\\models").resolve("bundle.zip")),
                paths);
    }

    @Test
    void returnsEmptyListForEmptyOrNullWin32Buffer() {
        assertTrue(DesktopPickerBackend.parseWin32FileBuffer(null).isEmpty());
        assertTrue(DesktopPickerBackend.parseWin32FileBuffer(new char[0]).isEmpty());
        assertTrue(DesktopPickerBackend.parseWin32FileBuffer("\0\0".toCharArray()).isEmpty());
    }

    @Test
    void buildsDoubleNullTerminatedWin32FilterString() {
        char[] filterChars = DesktopPickerBackend.buildWin32FilterChars();
        assertTrue(filterChars.length >= 2);
        assertEquals('\0', filterChars[filterChars.length - 1]);
        assertEquals('\0', filterChars[filterChars.length - 2]);
        String joined = new String(filterChars);
        assertTrue(joined.contains("*.ysm;*.mxc;*.zip;*.bbmodel;*.gltf;*.glb"));
        assertTrue(joined.contains("All Files (*.*)\0*.*\0\0"));
    }
}
