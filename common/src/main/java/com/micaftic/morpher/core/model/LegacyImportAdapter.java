package com.micaftic.morpher.core.model;

import com.micaftic.morpher.resource.bbmodel.ZipModelSniffer;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Switchable legacy baseline implementation of {@link ModelImportPort}.
 *
 * <p>Preserves legacy YSM, ZIP/Figura/BBModel, glTF/GLB, and Bedrock detection without touching
 * {@code dev.spm.core}. Paired with {@code CoreImportFacade} during shadow and gradual cutover.</p>
 */
public final class LegacyImportAdapter implements ModelImportPort {
    public static final LegacyImportAdapter INSTANCE = new LegacyImportAdapter();

    private LegacyImportAdapter() {
    }

    @Override
    public String adapterId() {
        return "legacy-importer-v1";
    }

    @Override
    public boolean supportsSourceName(String sourceName) {
        if (sourceName == null) {
            return false;
        }
        String lower = sourceName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ysm")
                || lower.endsWith(".zip")
                || lower.endsWith(".bbmodel")
                || lower.endsWith(".gltf")
                || lower.endsWith(".glb")
                || lower.endsWith(".geo.json")
                || lower.endsWith("geometry.json");
    }

    @Override
    public ProbeResult probe(byte[] payload, String sourceName) {
        String lower = sourceName == null ? "" : sourceName.toLowerCase(Locale.ROOT);
        if (payload == null || payload.length == 0) {
            return new ProbeResult("UNKNOWN", "UNSUPPORTED", false, -1, -1, -1, List.of("empty-payload"));
        }
        if (lower.endsWith(".ysm") || hasYsgpHeader(payload)) {
            return new ProbeResult("YSM_NATIVE", "YSM_NATIVE", true, -1, -1, -1, List.of());
        }
        if (lower.endsWith(".gltf") || lower.endsWith(".glb")) {
            return new ProbeResult("GLTF_GLB", "GLTF", false, -1, -1, -1, List.of());
        }
        if (lower.endsWith(".bbmodel")) {
            return new ProbeResult("BBMODEL_PROJECT", "BBMODEL_PROJECT", false, -1, -1, -1, List.of());
        }
        if (lower.endsWith(".geo.json") || lower.endsWith("geometry.json")) {
            return new ProbeResult("BEDROCK_PACK", "BEDROCK_PACK", false, -1, -1, -1, List.of());
        }
        if (lower.endsWith(".zip") || isZipHeader(payload)) {
            ZipModelSniffer sniff = ZipModelSniffer.sniff(payload, 64L * 1024L * 1024L);
            return switch (sniff.kind) {
                case FIGURA_AVATAR -> new ProbeResult("FIGURA_AVATAR", "FIGURA_PACKAGE", true, -1, -1, -1, List.of());
                case PLAIN_BBMODEL -> new ProbeResult("BBMODEL_PACK", "BBMODEL_PACK", true, -1, -1, -1, List.of());
                case BEDROCK_PACK -> new ProbeResult("BEDROCK_PACK", "BEDROCK_PACK", true, -1, -1, -1, List.of());
                case YSM_FOLDER -> new ProbeResult("YSM_LEGACY_ARCHIVE", "YSM_NATIVE", true, -1, -1, -1, List.of());
                case UNKNOWN -> new ProbeResult("UNKNOWN", "UNKNOWN", true, -1, -1, -1, List.of("unknown-zip-layout"));
            };
        }
        if (lower.endsWith(".mxc")) {
            return new ProbeResult("YSM_V3_CONTAINER", "LEGACY_UNSUPPORTED_MXC", true, -1, -1, -1,
                    List.of("mxc-requires-core"));
        }
        return new ProbeResult("UNKNOWN", "UNKNOWN", false, -1, -1, -1, List.of());
    }

    private static boolean hasYsgpHeader(byte[] payload) {
        return payload.length >= 4
                && payload[0] == 'Y'
                && payload[1] == 'S'
                && payload[2] == 'G'
                && payload[3] == 'P';
    }

    private static boolean isZipHeader(byte[] payload) {
        return payload.length >= 4
                && payload[0] == 'P'
                && payload[1] == 'K'
                && (payload[2] == 3 || payload[2] == 5 || payload[2] == 7);
    }
}
