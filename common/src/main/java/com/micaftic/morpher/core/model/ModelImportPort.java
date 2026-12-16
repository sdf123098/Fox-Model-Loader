package com.micaftic.morpher.core.model;

import java.util.List;

/**
 * Domain import port separating source format probing/routing from concrete parsers.
 *
 * <p>No {@code dev.spm.core.*} types may cross this port: implementations inside
 * {@code com.micaftic.morpher.spmcore} translate Core types into plain domain summaries.</p>
 */
public interface ModelImportPort {

    /** Stable identifier of the backing importer implementation. */
    String adapterId();

    /** Inspects an uncompiled payload and returns its classified kind, host route, and notes. */
    ProbeResult probe(byte[] payload, String sourceName);

    /** Returns true if the adapter handles the given file extension/name. */
    boolean supportsSourceName(String sourceName);

    record ProbeResult(
            String formatKind,
            String route,
            boolean container,
            int primaryBoneCount,
            int primaryMeshVertexCount,
            int animationCount,
            List<String> diagnostics
    ) {
        public ProbeResult {
            diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
        }
    }
}
