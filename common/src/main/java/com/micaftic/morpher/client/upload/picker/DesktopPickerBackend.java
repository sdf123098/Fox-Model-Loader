package com.micaftic.morpher.client.upload.picker;

import com.micaftic.morpher.YesSteveModel;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.io.FilenameFilter;
import java.util.concurrent.CompletableFuture;

/**
 * 桌面 JVM 文件对话框后端（1.2.7 §24.6，自 {@code ModelImportFilePicker} 等价搬运）。
 *
 * <p>非 Android 运行时可用：优先 {@code java.awt.FileDialog}，回退 {@code javax.swing.JFileChooser}。
 * 过滤器模式、回退顺序与错误抑制（suppressed）行为原样保留。
 */
public final class DesktopPickerBackend {
    private static final String FILE_FILTER_PATTERN = "*.ysm;*.mxc;*.zip;*.bbmodel;*.gltf;*.glb";

    static boolean tryStartJvmFileDialog() {
        if (FilePickerCoordinator.isAndroidRuntime()) {
            FilePickerCoordinator.rememberPickerProbe("JVM file picker skipped on Android runtime");
            return false;
        }
        if (canUseNativeDesktopDialog()) {
            CompletableFuture.runAsync(DesktopPickerBackend::showNativeDesktopFileDialog);
            FilePickerCoordinator.clearLastError();
            return true;
        }
        if (FilePickerCoordinator.isHeadlessGraphicsEnvironment()) {
            FilePickerCoordinator.rememberPickerProbe("JVM file picker skipped: headless graphics environment");
            return false;
        }
        try {
            Class.forName("java.awt.FileDialog");
            Class.forName("java.awt.Frame");
            CompletableFuture.runAsync(DesktopPickerBackend::showJvmFileDialog);
            FilePickerCoordinator.clearLastError();
            return true;
        } catch (Throwable t) {
            FilePickerCoordinator.rememberPickerProbe("AWT FileDialog unavailable: " + FilePickerCoordinator.safeMessage(t));
        }
        try {
            Class.forName("javax.swing.JFileChooser");
            CompletableFuture.runAsync(DesktopPickerBackend::showJvmFileDialog);
            FilePickerCoordinator.clearLastError();
            return true;
        } catch (Throwable t) {
            FilePickerCoordinator.rememberPickerProbe("Swing JFileChooser unavailable: " + FilePickerCoordinator.safeMessage(t));
        }
        return false;
    }

    private static void showJvmFileDialog() {
        Throwable awtError = null;
        try {
            if (showAwtFileDialog()) {
                return;
            }
        } catch (Throwable t) {
            awtError = t;
            FilePickerCoordinator.rememberPickerProbe("AWT FileDialog failed: " + FilePickerCoordinator.safeMessage(t));
        }
        try {
            if (showSwingFileChooser()) {
                return;
            }
        } catch (Throwable t) {
            if (awtError != null) {
                t.addSuppressed(awtError);
            }
            FilePickerCoordinator.setError(FilePickerCoordinator.error("gui.foxmodelloader.import.error.open_picker", FilePickerCoordinator.safeMessage(t)));
            YesSteveModel.LOGGER.warn("[SM] Failed to open JVM file picker", t);
        }
    }

    private static boolean showAwtFileDialog() throws Exception {
        Class<?> fileDialogClass = Class.forName("java.awt.FileDialog");
        Class<?> frameClass = Class.forName("java.awt.Frame");
        int loadMode = fileDialogClass.getField("LOAD").getInt(null);
        Object dialog = fileDialogClass.getConstructor(frameClass, String.class, int.class)
                .newInstance(null, Component.translatable("gui.foxmodelloader.import.title").getString(), loadMode);
        fileDialogClass.getMethod("setFile", String.class).invoke(dialog, FILE_FILTER_PATTERN);
        fileDialogClass.getMethod("setFilenameFilter", FilenameFilter.class).invoke(dialog, (FilenameFilter) (dir, name) -> FilePickerCoordinator.isImportFileName(name));
        try {
            fileDialogClass.getMethod("setMultipleMode", boolean.class).invoke(dialog, true);
        } catch (NoSuchMethodException ignored) {
        }
        fileDialogClass.getMethod("setVisible", boolean.class).invoke(dialog, true);
        try {
            Object files = fileDialogClass.getMethod("getFiles").invoke(dialog);
            if (files instanceof File[] selectedFiles && selectedFiles.length > 0) {
                fileDialogClass.getMethod("dispose").invoke(dialog);
                for (File selected : selectedFiles) {
                    FilePickerCoordinator.completeFile(selected);
                }
                return true;
            }
        } catch (NoSuchMethodException ignored) {
        }
        Object directory = fileDialogClass.getMethod("getDirectory").invoke(dialog);
        Object file = fileDialogClass.getMethod("getFile").invoke(dialog);
        try {
            fileDialogClass.getMethod("dispose").invoke(dialog);
        } catch (Throwable ignored) {
        }
        if (file == null) {
            FilePickerCoordinator.setError(Component.translatable("gui.foxmodelloader.import.error.cancelled"));
            return true;
        }
        File selected = new File(directory == null ? "" : String.valueOf(directory), String.valueOf(file));
        FilePickerCoordinator.completeFile(selected);
        return true;
    }

    private static boolean showSwingFileChooser() throws Exception {
        Class<?> chooserClass = Class.forName("javax.swing.JFileChooser");
        Object chooser = chooserClass.getDeclaredConstructor().newInstance();
        chooserClass.getMethod("setDialogTitle", String.class).invoke(chooser, Component.translatable("gui.foxmodelloader.import.title").getString());
        chooserClass.getMethod("setMultiSelectionEnabled", boolean.class).invoke(chooser, true);
        try {
            Class<?> filterClass = Class.forName("javax.swing.filechooser.FileNameExtensionFilter");
            Object filter = filterClass.getConstructor(String.class, String[].class)
                    .newInstance(FilePickerCoordinator.FILE_FILTER_DESCRIPTION, new String[]{"ysm", "zip", "bbmodel", "gltf", "glb"});
            chooserClass.getMethod("setFileFilter", Class.forName("javax.swing.filechooser.FileFilter")).invoke(chooser, filter);
        } catch (Throwable t) {
            FilePickerCoordinator.rememberPickerProbe("Swing file filter unavailable: " + FilePickerCoordinator.safeMessage(t));
        }
        int result = (Integer) chooserClass.getMethod("showOpenDialog", Class.forName("java.awt.Component")).invoke(chooser, new Object[]{null});
        int approve = chooserClass.getField("APPROVE_OPTION").getInt(null);
        if (result != approve) {
            FilePickerCoordinator.setError(Component.translatable("gui.foxmodelloader.import.error.cancelled"));
            return true;
        }
        Object selectedFiles = chooserClass.getMethod("getSelectedFiles").invoke(chooser);
        if (selectedFiles instanceof File[] files && files.length > 0) {
            for (File file : files) {
                FilePickerCoordinator.completeFile(file);
            }
            return true;
        }
        Object selectedFile = chooserClass.getMethod("getSelectedFile").invoke(chooser);
        if (!(selectedFile instanceof File file)) {
            FilePickerCoordinator.setError(Component.translatable("gui.foxmodelloader.import.error.no_file"));
            return true;
        }
        FilePickerCoordinator.completeFile(file);
        return true;
    }

    private static boolean canUseNativeDesktopDialog() {
        if (FilePickerCoordinator.isAndroidRuntime()) {
            return false;
        }
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        return os.contains("win") || os.contains("mac") || os.contains("nux") || os.contains("nix");
    }

    private static void showNativeDesktopFileDialog() {
        try {
            NativePickResult result = pickWithOsDialog();
            if (result.cancelled()) {
                FilePickerCoordinator.setError(Component.translatable("gui.foxmodelloader.import.error.cancelled"));
                return;
            }
            if (result.paths() != null) {
                if (result.paths().isEmpty()) {
                    FilePickerCoordinator.setError(Component.translatable("gui.foxmodelloader.import.error.no_file"));
                    return;
                }
                for (java.nio.file.Path path : result.paths()) {
                    FilePickerCoordinator.completeFile(path.toFile());
                }
                return;
            }
            if (!FilePickerCoordinator.isHeadlessGraphicsEnvironment()) {
                showJvmFileDialog();
                return;
            }
            FilePickerCoordinator.setError(FilePickerCoordinator.error(
                    "gui.foxmodelloader.import.error.open_picker",
                    result.failure() == null ? "no desktop file dialog available" : result.failure()));
        } catch (Throwable t) {
            FilePickerCoordinator.setError(FilePickerCoordinator.error(
                    "gui.foxmodelloader.import.error.open_picker",
                    FilePickerCoordinator.safeMessage(t)));
            com.micaftic.morpher.YesSteveModel.LOGGER.warn("[SM] Native desktop file picker failed", t);
        }
    }

    private static NativePickResult pickWithOsDialog() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) {
            NativePickResult win32 = pickWithWin32ComDlg();
            if (win32.cancelled() || win32.paths() != null) {
                return win32;
            }
            NativePickResult ps = pickWithWindowsPowershell();
            if (ps.cancelled() || ps.paths() != null) {
                return ps;
            }
            return new NativePickResult(false, null,
                    win32.failure() != null ? win32.failure() : ps.failure());
        }
        if (os.contains("mac")) {
            return pickWithOsascript();
        }
        NativePickResult zenity = pickWithZenity();
        if (zenity.cancelled() || zenity.paths() != null) {
            return zenity;
        }
        return pickWithKdialog();
    }

    private static NativePickResult pickWithWin32ComDlg() {
        final int ofnReadOnly = 0;
        final int ofnAllowMultiselect = 0x00000200;
        final int ofnPathMustExist = 0x00000800;
        final int ofnFileMustExist = 0x00001000;
        final int ofnNoChangeDir = 0x00000008;
        final int ofnExplorer = 0x00080000;
        final int maxFileChars = 65536;
        final int coinitApartmentThreaded = 0x2;
        final int coinitDisableOle1Dde = 0x4;
        final int sOk = 0;
        final int sFalse = 1;

        if (java.lang.foreign.ValueLayout.ADDRESS.byteSize() != 8L) {
            return new NativePickResult(false, null, "Win32 FFM dialog requires 64-bit JVM");
        }

        boolean comInitialized = false;
        java.lang.foreign.SymbolLookup ole32 = null;
        try (java.lang.foreign.Arena arena = java.lang.foreign.Arena.ofConfined()) {
            java.lang.foreign.Linker linker = java.lang.foreign.Linker.nativeLinker();
            try {
                ole32 = java.lang.foreign.SymbolLookup.libraryLookup("ole32", arena);
                var coInit = ole32.find("CoInitializeEx");
                if (coInit.isPresent()) {
                    var mh = linker.downcallHandle(coInit.get(),
                            java.lang.foreign.FunctionDescriptor.of(
                                    java.lang.foreign.ValueLayout.JAVA_INT,
                                    java.lang.foreign.ValueLayout.ADDRESS,
                                    java.lang.foreign.ValueLayout.JAVA_INT));
                    int hr = (int) mh.invokeExact(java.lang.foreign.MemorySegment.NULL,
                            coinitApartmentThreaded | coinitDisableOle1Dde);
                    comInitialized = (hr == sOk || hr == sFalse);
                }
            } catch (Throwable ignored) {
                ole32 = null;
            }

            java.lang.foreign.SymbolLookup comdlg32 = java.lang.foreign.SymbolLookup.libraryLookup("comdlg32", arena);
            var getOpenFileNameSym = comdlg32.find("GetOpenFileNameW");
            if (getOpenFileNameSym.isEmpty()) {
                return new NativePickResult(false, null, "GetOpenFileNameW symbol missing");
            }
            var getOpenFileName = linker.downcallHandle(getOpenFileNameSym.get(),
                    java.lang.foreign.FunctionDescriptor.of(
                            java.lang.foreign.ValueLayout.JAVA_INT,
                            java.lang.foreign.ValueLayout.ADDRESS));

            java.lang.foreign.MemorySegment fileBuf = arena.allocate((long) maxFileChars * Character.BYTES);
            java.lang.foreign.MemorySegment filterBuf = arena.allocateFrom(
                    java.lang.foreign.ValueLayout.JAVA_CHAR, buildWin32FilterChars());
            java.lang.foreign.MemorySegment titleBuf = arena.allocateFrom(
                    java.lang.foreign.ValueLayout.JAVA_CHAR, "Select Model File\0".toCharArray());

            // Win64 OPENFILENAMEW struct size is 152 bytes.
            java.lang.foreign.MemorySegment ofn = arena.allocate(152L);
            ofn.set(java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED, 0L, 152);
            ofn.set(java.lang.foreign.ValueLayout.ADDRESS_UNALIGNED, 24L, filterBuf);
            ofn.set(java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED, 44L, 1);
            ofn.set(java.lang.foreign.ValueLayout.ADDRESS_UNALIGNED, 48L, fileBuf);
            ofn.set(java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED, 56L, maxFileChars);
            ofn.set(java.lang.foreign.ValueLayout.ADDRESS_UNALIGNED, 88L, titleBuf);
            ofn.set(java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED, 96L,
                    ofnReadOnly | ofnAllowMultiselect | ofnExplorer | ofnPathMustExist | ofnFileMustExist | ofnNoChangeDir);

            int ok = (int) getOpenFileName.invokeExact(ofn);
            if (ok == 0) {
                int extErr = readCommDlgExtendedError(linker, comdlg32);
                if (extErr == 0) {
                    return new NativePickResult(true, null, null);
                }
                return new NativePickResult(false, null, "CommDlgExtendedError=0x" + Integer.toHexString(extErr));
            }
            char[] chars = fileBuf.toArray(java.lang.foreign.ValueLayout.JAVA_CHAR);
            return new NativePickResult(false, parseWin32FileBuffer(chars), null);
        } catch (Throwable t) {
            FilePickerCoordinator.rememberPickerProbe("Win32 GetOpenFileNameW unavailable: " + FilePickerCoordinator.safeMessage(t));
            return new NativePickResult(false, null, FilePickerCoordinator.safeMessage(t));
        } finally {
            if (comInitialized && ole32 != null) {
                try (java.lang.foreign.Arena cleanupArena = java.lang.foreign.Arena.ofConfined()) {
                    var coUninit = java.lang.foreign.SymbolLookup.libraryLookup("ole32", cleanupArena)
                            .find("CoUninitialize");
                    if (coUninit.isPresent()) {
                        var mh = java.lang.foreign.Linker.nativeLinker().downcallHandle(
                                coUninit.get(), java.lang.foreign.FunctionDescriptor.ofVoid());
                        mh.invokeExact();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static int readCommDlgExtendedError(
            java.lang.foreign.Linker linker, java.lang.foreign.SymbolLookup comdlg32) {
        try {
            var sym = comdlg32.find("CommDlgExtendedError");
            if (sym.isEmpty()) {
                return -1;
            }
            var mh = linker.downcallHandle(sym.get(),
                    java.lang.foreign.FunctionDescriptor.of(java.lang.foreign.ValueLayout.JAVA_INT));
            return (int) mh.invokeExact();
        } catch (Throwable t) {
            return -1;
        }
    }

    static char[] buildWin32FilterChars() {
        String filter = FilePickerCoordinator.FILE_FILTER_DESCRIPTION
                + "\0*.ysm;*.mxc;*.zip;*.bbmodel;*.gltf;*.glb\0All Files (*.*)\0*.*\0\0";
        return filter.toCharArray();
    }

    static java.util.List<java.nio.file.Path> parseWin32FileBuffer(char[] buffer) {
        if (buffer == null || buffer.length == 0) {
            return java.util.List.of();
        }
        java.util.List<String> tokens = new java.util.ArrayList<>();
        int start = 0;
        for (int i = 0; i < buffer.length; i++) {
            if (buffer[i] == '\0') {
                if (i == start) {
                    break;
                }
                tokens.add(new String(buffer, start, i - start));
                start = i + 1;
            }
        }
        if (tokens.isEmpty()) {
            return java.util.List.of();
        }
        if (tokens.size() == 1) {
            return java.util.List.of(java.nio.file.Path.of(tokens.get(0)));
        }
        java.nio.file.Path directory = java.nio.file.Path.of(tokens.get(0));
        java.util.List<java.nio.file.Path> paths = new java.util.ArrayList<>(tokens.size() - 1);
        for (int i = 1; i < tokens.size(); i++) {
            paths.add(directory.resolve(tokens.get(i)));
        }
        return paths;
    }

    private static NativePickResult pickWithWindowsPowershell() {
        String filter = FilePickerCoordinator.FILE_FILTER_DESCRIPTION
                + "|*.ysm;*.mxc;*.zip;*.bbmodel;*.gltf;*.glb|All Files (*.*)|*.*";
        String script = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; "
                + "Add-Type -AssemblyName System.Windows.Forms; "
                + "$d=New-Object System.Windows.Forms.OpenFileDialog; "
                + "$d.Multiselect=$true; "
                + "$d.Filter='" + filter.replace("'", "''") + "'; "
                + "if($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK){ "
                + "$d.FileNames | ForEach-Object { [Console]::Out.WriteLine($_) } "
                + "} else { exit 2 }";
        try {
            ProcessResult proc = runDialogProcess(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", script);
            if (proc.exitCode() == 2) {
                return new NativePickResult(true, null, null);
            }
            if (proc.exitCode() != 0) {
                return new NativePickResult(false, null, "PowerShell dialog exited with " + proc.exitCode());
            }
            return new NativePickResult(false, parseLinesToPaths(proc.stdoutLines()), null);
        } catch (Throwable t) {
            return new NativePickResult(false, null, FilePickerCoordinator.safeMessage(t));
        }
    }

    private static NativePickResult pickWithOsascript() {
        String script = "set chosen to choose file with prompt \"Select Model File\" with multiple selections allowed\n"
                + "set output to \"\"\n"
                + "repeat with f in chosen\n"
                + "  set output to output & POSIX path of f & linefeed\n"
                + "end repeat\n"
                + "return output";
        try {
            ProcessResult proc = runDialogProcess("osascript", "-e", script);
            if (proc.exitCode() != 0) {
                return new NativePickResult(true, null, null);
            }
            return new NativePickResult(false, parseLinesToPaths(proc.stdoutLines()), null);
        } catch (Throwable t) {
            return new NativePickResult(false, null, FilePickerCoordinator.safeMessage(t));
        }
    }

    private static NativePickResult pickWithZenity() {
        try {
            ProcessResult proc = runDialogProcess(
                    "zenity", "--file-selection", "--multiple", "--separator=\n",
                    "--title=Select Model File",
                    "--file-filter=Model Files | *.ysm *.mxc *.zip *.bbmodel *.gltf *.glb",
                    "--file-filter=All Files | *");
            if (proc.exitCode() == 1) {
                return new NativePickResult(true, null, null);
            }
            if (proc.exitCode() != 0) {
                return new NativePickResult(false, null, "zenity exited with " + proc.exitCode());
            }
            return new NativePickResult(false, parseLinesToPaths(proc.stdoutLines()), null);
        } catch (Throwable t) {
            return new NativePickResult(false, null, FilePickerCoordinator.safeMessage(t));
        }
    }

    private static NativePickResult pickWithKdialog() {
        try {
            ProcessResult proc = runDialogProcess(
                    "kdialog", "--getopenfilename", ".",
                    "*.ysm *.mxc *.zip *.bbmodel *.gltf *.glb|Model Files",
                    "--multiple", "--separate-output", "--title", "Select Model File");
            if (proc.exitCode() == 1) {
                return new NativePickResult(true, null, null);
            }
            if (proc.exitCode() != 0) {
                return new NativePickResult(false, null, "kdialog exited with " + proc.exitCode());
            }
            return new NativePickResult(false, parseLinesToPaths(proc.stdoutLines()), null);
        } catch (Throwable t) {
            return new NativePickResult(false, null, FilePickerCoordinator.safeMessage(t));
        }
    }

    private static java.util.List<java.nio.file.Path> parseLinesToPaths(java.util.List<String> lines) {
        java.util.List<java.nio.file.Path> paths = new java.util.ArrayList<>();
        for (String line : lines) {
            if (line != null && !line.isBlank()) {
                paths.add(java.nio.file.Path.of(line.trim()));
            }
        }
        return paths;
    }

    private static ProcessResult runDialogProcess(String... command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(false);
        Process process = pb.start();
        java.util.List<String> lines = new java.util.ArrayList<>();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(process.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        int exitCode = process.waitFor();
        return new ProcessResult(exitCode, lines);
    }

    private record NativePickResult(boolean cancelled, java.util.List<java.nio.file.Path> paths, String failure) {
    }

    private record ProcessResult(int exitCode, java.util.List<String> stdoutLines) {
    }

    private DesktopPickerBackend() {
    }
}
