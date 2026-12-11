from pathlib import Path


REPO = Path(__file__).resolve().parents[1]


def resolve(relative: str) -> Path:
    """The unified repository keeps shared files in common/ and loader-specific ones in
    fabric/ or neoforge/; retry the logical path under every module root."""
    for root in ("common", "fabric", "neoforge"):
        candidate = REPO / root / relative
        if candidate.is_file():
            return candidate
    raise FileNotFoundError(f"{relative} not found under common/, fabric/ or neoforge/")


source = resolve("src/main/java/com/micaftic/morpher/mixin/client/EntityRenderDispatcherMixin.java")
submit_buffer = resolve("src/main/java/com/micaftic/morpher/client/renderer/SubmitMultiBufferSource.java")
maid_renderer = resolve("src/main/java/com/micaftic/morpher/client/renderer/MaidEntityRenderer.java")

text = source.read_text(encoding="utf-8")
errors = []

if "new SubmitMultiBufferSource(collector, poseStack)" not in text:
    errors.append("EntityRenderDispatcherMixin must create a SubmitMultiBufferSource for MC 26.2 rendering.")
if "getLegacyBufferSourceOrNull" in text:
    errors.append("EntityRenderDispatcherMixin must not use removed renderBuffers().bufferSource() compatibility path.")
if ".endBatch()" in text:
    errors.append("EntityRenderDispatcherMixin must not flush SubmitMultiBufferSource via endBatch().")
if "collector.submitCustomGeometry" not in submit_buffer.read_text(encoding="utf-8"):
    errors.append("SubmitMultiBufferSource must submit recorded geometry to the collector.")
if "SubmitNodeCollector collector" not in maid_renderer.read_text(encoding="utf-8"):
    errors.append("Maid renderer must receive the submit collector.")

label = REPO.name.replace("Fox-Model-Loader-", "")
if errors:
    print(f"FAIL: {label} maid submit-render regression check")
    for error in errors:
        print(f" - {error}")
    raise SystemExit(1)

print(f"PASS: {label} maid submit-render regression check")
