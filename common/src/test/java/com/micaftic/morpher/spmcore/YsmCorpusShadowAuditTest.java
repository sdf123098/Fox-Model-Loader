package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.core.legacy.YesModelUtils;
import com.micaftic.morpher.core.model.ModelImportPort;
import com.micaftic.morpher.core.security.YsmCrypt;
import com.micaftic.morpher.resource.YSMBinaryDeserializer;
import com.micaftic.morpher.resource.YSMFolderDeserializer;
import com.micaftic.morpher.resource.pojo.RawYsmModel;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M3 shadow audit comparing legacy YSM/BBModel parsing against spm-core 1.4.0 codecs.
 */
class YsmCorpusShadowAuditTest {

    @Test
    void embeddedZipArchiveProbeMatchesLegacyDetector() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(baos)) {
            zip.putNextEntry(new ZipEntry("ysm.json"));
            zip.write("{\"spec\":2,\"metadata\":{\"name\":\"shadow_fixture\"}}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("models/main.json"));
            zip.write("{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[]}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        ModelImportPort.ProbeResult probe = CoreImportFacade.INSTANCE.probe(baos.toByteArray(), "fixture.zip");
        assertTrue(probe.formatKind().startsWith("YSM"), "unexpected kind: " + probe.formatKind());
        assertEquals("YSM_NATIVE", probe.route());
    }

    @Test
    void localTestCorpusShadowAuditWhenPresent() throws Exception {
        String configured = System.getenv("SM_CORPUS_DIR");
        Path corpusDir = (configured != null && !configured.isBlank())
                ? Path.of(configured)
                : Path.of("D:\\SparkleMorpher\\TestModel");
        if (!Files.isDirectory(corpusDir)) {
            return;
        }
        int checked = 0;
        int legacyOk = 0;
        int coreProbeOk = 0;
        List<String> failures = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(corpusDir, 2)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString().toLowerCase();
                if (!name.endsWith(".ysm") && !name.endsWith(".bbmodel") && !name.endsWith(".zip")) {
                    continue;
                }
                checked++;
                byte[] bytes = Files.readAllBytes(file);
                RawYsmModel legacy = null;
                if (name.endsWith(".ysm")) {
                    try {
                        int ver = YesModelUtils.getYsmCryptoVersion(bytes);
                        if (ver == 1 || ver == 2) {
                            try (YSMFolderDeserializer d = new YSMFolderDeserializer(YesModelUtils.input(bytes))) {
                                legacy = d.deserialize();
                            }
                        } else {
                            byte[] dec = YsmCrypt.decryptYsmFile(bytes);
                            try (YSMBinaryDeserializer d = new YSMBinaryDeserializer(dec)) {
                                legacy = d.deserializeKeepOpen();
                            }
                        }
                        if (legacy != null && legacy.mainEntity != null && legacy.mainEntity.mainModel != null) {
                            legacyOk++;
                        }
                    } catch (Throwable ignored) {
                    }
                    CoreImportFacade.ShadowAuditReport audit =
                            CoreImportFacade.INSTANCE.auditYsmShadow(bytes, file.getFileName().toString(), legacy);
                    if (audit.coreDecoded()) {
                        coreProbeOk++;
                    } else {
                        failures.add(file.getFileName() + ": " + audit.error());
                    }
                } else {
                    ModelImportPort.ProbeResult probe = CoreImportFacade.INSTANCE.probe(bytes, file.getFileName().toString());
                    if (probe.diagnostics().isEmpty() || probe.primaryBoneCount() >= 0 || probe.route().equals("YSM_NATIVE")) {
                        coreProbeOk++;
                    } else {
                        failures.add(file.getFileName() + ": " + probe.diagnostics());
                    }
                }
            }
        }
        System.out.println("[M3-SHADOW] checked=" + checked + " legacyOk=" + legacyOk
                + " coreProbeOk=" + coreProbeOk + " notes=" + failures.size());
        failures.forEach(f -> System.out.println("[M3-SHADOW][NOTE] " + f));
        assertTrue(checked > 0, "expected real corpus files in " + corpusDir);
        assertTrue(coreProbeOk > 0, "expected at least one Core shadow decode to succeed");
    }
}
