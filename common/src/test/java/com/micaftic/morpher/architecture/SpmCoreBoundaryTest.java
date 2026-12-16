package com.micaftic.morpher.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Enforces M1: {@code com.micaftic.morpher.spmcore} is the sole production package permitted
 * to import or directly reference {@code dev.spm.core}.
 */
class SpmCoreBoundaryTest {
    private static final Pattern CORE_REFERENCE = Pattern.compile("\\bdev\\.spm\\.core(?:\\.[A-Za-z_$][\\w$]*)+");

    @Test
    void onlySpmCoreAdapterNamespaceMayReferenceCoreTypes() throws IOException {
        Path repository = locateRepository();
        List<String> violations = new ArrayList<>();
        for (Path sourceRoot : sourceRoots(repository)) {
            if (!Files.isDirectory(sourceRoot)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(sourceRoot)) {
                files.filter(path -> path.toString().endsWith(".java")).forEach(file -> {
                    String normalized = file.toString().replace('\\', '/');
                    if (normalized.contains("/com/micaftic/morpher/spmcore/")) {
                        return;
                    }
                    try {
                        String code = stripComments(Files.readString(file, StandardCharsets.UTF_8));
                        if (CORE_REFERENCE.matcher(code).find()) {
                            violations.add(repository.relativize(file).toString());
                        }
                    } catch (IOException exception) {
                        throw new BoundaryScanException(exception);
                    }
                });
            } catch (BoundaryScanException exception) {
                throw exception.getCause();
            }
        }
        assertTrue(violations.isEmpty(),
                "dev.spm.core references leaked outside com.micaftic.morpher.spmcore: " + violations);
    }

    private static List<Path> sourceRoots(Path repository) {
        return List.of(
                repository.resolve("common/src/main/java"),
                repository.resolve("fabric/src/main/java"),
                repository.resolve("neoforge/src/main/java"),
                repository.resolve("common/src/native/java"),
                repository.resolve("fabric/src/native/java"),
                repository.resolve("neoforge/src/native/java"),
                repository.resolve("common/src/curseforge/java"),
                repository.resolve("fabric/src/curseforge/java"),
                repository.resolve("neoforge/src/curseforge/java")
        );
    }

    private static String stripComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int mode = 0; // 0 code, 1 line comment, 2 block comment, 3 string, 4 char
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            char next = i + 1 < source.length() ? source.charAt(i + 1) : 0;
            if (mode == 0) {
                if (c == '/' && next == '/') {
                    out.append("  ");
                    i++;
                    mode = 1;
                } else if (c == '/' && next == '*') {
                    out.append("  ");
                    i++;
                    mode = 2;
                } else {
                    out.append(c);
                    if (c == '"') {
                        mode = 3;
                    } else if (c == '\'') {
                        mode = 4;
                    }
                }
            } else if (mode == 1) {
                if (c == '\n' || c == '\r') {
                    out.append(c);
                    mode = 0;
                } else {
                    out.append(' ');
                }
            } else if (mode == 2) {
                if (c == '*' && next == '/') {
                    out.append("  ");
                    i++;
                    mode = 0;
                } else {
                    out.append(c == '\n' || c == '\r' ? c : ' ');
                }
            } else {
                out.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if ((mode == 3 && c == '"') || (mode == 4 && c == '\'')) {
                    mode = 0;
                }
            }
        }
        return out.toString();
    }

    private static Path locateRepository() {
        Path current = Paths.get("").toAbsolutePath();
        while (current != null && !Files.isRegularFile(current.resolve(".github/workflows/ci.yml"))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("Could not locate repository root");
        }
        return current;
    }

    private static final class BoundaryScanException extends RuntimeException {
        private BoundaryScanException(IOException cause) {
            super(cause);
        }

        @Override
        public synchronized IOException getCause() {
            return (IOException) super.getCause();
        }
    }
}
