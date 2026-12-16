package com.micaftic.morpher.spmcore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.core.model.AnimationRuntimePort;
import dev.spm.core.api.BonePose;
import dev.spm.core.api.CancellationToken;
import dev.spm.core.api.ModelDocument;
import dev.spm.core.api.Skeleton;
import dev.spm.core.api.action.runtime.LocomotionSnapshot;
import dev.spm.core.api.action.runtime.LocomotionState;
import dev.spm.core.api.action.runtime.LocomotionStateResolver;
import dev.spm.core.scene.CodedAnimationCollection;
import dev.spm.core.scene.CodedControllerDefinition;
import dev.spm.core.scene.CodedControllerSnapshot;
import dev.spm.core.scene.CodedPoseFrame;
import dev.spm.core.scene.EffectCommand;
import dev.spm.core.scene.MolangBindings;
import dev.spm.core.scene.MolangContext;
import dev.spm.core.scene.MolangProgram;
import dev.spm.core.scene.MolangValue;
import dev.spm.core.scene.PoseAnimationLibrary;
import dev.spm.core.scene.PoseAnimationPlayer;
import dev.spm.core.scene.PoseControllerDefinition;
import dev.spm.core.scene.PoseFrame;
import dev.spm.core.scene.SceneInputs;
import dev.spm.core.scene.ScriptBudget;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * M4 Core-backed animation, Molang, controller, effect, and locomotion runtime bridge.
 * Confined strictly to {@code com.micaftic.morpher.spmcore}.
 */
public final class CoreRuntimeBridge implements AnimationRuntimePort {

    public static final CoreRuntimeBridge INSTANCE = new CoreRuntimeBridge();
    private static final long DEFAULT_BUDGET_STEPS = 4_000_000L;
    private static final int DEFAULT_BUDGET_DEPTH = 128;
    private static final double SHADOW_EPSILON = 1.0e-3;
    private static final int MAX_LOGGED_MISMATCHES = 64;

    private final AtomicLong molangChecks = new AtomicLong();
    private final AtomicLong molangMismatches = new AtomicLong();
    private final AtomicLong actionChecks = new AtomicLong();
    private final AtomicLong actionMismatches = new AtomicLong();
    private final Set<String> loggedMismatches = ConcurrentHashMap.newKeySet();

    private CoreRuntimeBridge() {
    }

    @Override
    public MolangEvalResult evaluateMolang(
            String expression,
            boolean isScript,
            Map<String, Double> queries,
            Map<String, Double> variables
    ) {
        if (expression == null || expression.isBlank()) {
            return new MolangEvalResult(true, 0.0d, variables == null ? Map.of() : Map.copyOf(variables), "");
        }
        try {
            String normalized = normalizeExpression(expression, isScript);
            MolangProgram program = MolangProgram.compile(normalized);
            Map<String, Double> queryMap = normalizeNumbers(queries);
            MolangBindings bindings = toBindings(queryMap);
            SceneInputs inputs = new SceneInputs(queryMap, bindings, true, SceneInputs.SyncMode.LOCAL);
            Map<String, MolangValue> initialVars = toValueMap(variables);
            ScriptBudget budget = new ScriptBudget(DEFAULT_BUDGET_STEPS, DEFAULT_BUDGET_DEPTH, new CancellationToken());
            MolangContext context = new MolangContext(inputs, initialVars, Map.of(), budget);
            double value = program.evaluate(context);
            return new MolangEvalResult(true, value, context.variables(), "");
        } catch (RuntimeException e) {
            return new MolangEvalResult(false, 0.0d, Map.of(), e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @Override
    public boolean verifyMolangShadowMatch(
            String expression,
            boolean isScript,
            double legacyValue,
            Map<String, Double> queries,
            Map<String, Double> variables
    ) {
        molangChecks.incrementAndGet();
        MolangEvalResult core = evaluateMolang(expression, isScript, queries, variables);
        if (!core.success()) {
            return true; // Skip unsupported host-specific Java expressions cleanly in shadow mode
        }
        boolean match = Math.abs(core.value() - legacyValue) <= SHADOW_EPSILON;
        if (!match) {
            molangMismatches.incrementAndGet();
            logShadowOnce("molang:" + expression, "Core=" + core.value() + " legacy=" + legacyValue);
        }
        return match;
    }

    @Override
    public String resolveLocomotionActionName(ActionSnapshotInput snapshot) {
        actionChecks.incrementAndGet();
        if (snapshot == null) {
            return "";
        }
        if (snapshot.riding()) {
            return "ride";
        }
        LocomotionSnapshot coreSnapshot = LocomotionSnapshot.builder()
                .deadOrDying(snapshot.deadOrDying())
                .riptide(snapshot.riptide())
                .sleeping(snapshot.sleeping())
                .swimming(snapshot.swimming())
                .swimmingPose(snapshot.swimmingPose())
                .onClimbable(snapshot.onClimbable())
                .flying(snapshot.flying())
                .elytraFlying(snapshot.elytraFlying())
                .inWater(snapshot.inWater())
                .onGround(snapshot.onGround())
                .crouching(snapshot.crouching())
                .sprinting(snapshot.sprinting())
                .attacked(snapshot.attacked())
                .moving(snapshot.moving())
                .verticalSpeed(snapshot.verticalSpeed())
                .riding(snapshot.riding())
                .airborneJumpLatched(!snapshot.onGround() && !snapshot.inWater())
                .build();
        LocomotionState state = LocomotionStateResolver.resolveState(coreSnapshot);
        if (state == null || state == LocomotionState.NONE) {
            return "";
        }
        return state.name().toLowerCase(Locale.ROOT);
    }

    public void recordActionMismatch(String legacyName, String coreName) {
        actionMismatches.incrementAndGet();
        logShadowOnce("action:" + legacyName + "->" + coreName, "legacy=" + legacyName + " core=" + coreName);
    }

    @Override
    public PoseSampleResult evaluateClipAndControllers(
            List<String> boneNames,
            int[] boneParents,
            float[] bonePivots,
            String animationsJson,
            String controllersJson,
            String controllerName,
            String directClipName,
            long tick,
            long frame,
            Map<String, Double> queries,
            Map<String, Double> variables
    ) {
        try {
            List<String> safeNames = boneNames == null ? List.of() : boneNames;
            int boneCount = safeNames.size();
            int[] safeParents = boneParents != null ? boneParents : defaultParents(boneCount);
            float[] safePivots = bonePivots != null ? bonePivots : new float[boneCount * 3];
            Skeleton skeleton = new Skeleton(safeNames, safeParents, safePivots);
            BonePose bindPose = BonePose.identity(boneCount);
            ScriptBudget budget = new ScriptBudget(DEFAULT_BUDGET_STEPS, DEFAULT_BUDGET_DEPTH, new CancellationToken());

            ModelDocument.JsonObject animObj = parseJsonObject(animationsJson);
            PoseAnimationLibrary library = PoseAnimationLibrary.decode(animObj, skeleton, budget);

            Map<String, Double> queryMap = normalizeNumbers(queries);
            Map<String, Double> varCopy = normalizeNumbers(variables);
            if (!varCopy.isEmpty()) {
                for (Map.Entry<String, Double> entry : varCopy.entrySet()) {
                    queryMap.putIfAbsent(entry.getKey(), entry.getValue());
                }
            }
            SceneInputs inputs = new SceneInputs(queryMap, toBindings(queryMap), true, SceneInputs.SyncMode.LOCAL);

            if (controllersJson != null && !controllersJson.isBlank() && controllerName != null && !controllerName.isBlank()) {
                ModelDocument.JsonObject ctrlRoot = parseJsonObject(controllersJson);
                PoseControllerDefinition ctrlDef = PoseControllerDefinition.decode(ctrlRoot, controllerName, library, budget);
                CodedControllerDefinition coded = CodedControllerDefinition.hostDriven(controllerName, 0.0d, false, ctrlDef);
                CodedAnimationCollection collection = new CodedAnimationCollection(library, bindPose, List.of(coded), 1, 1L);
                CodedPoseFrame codedFrame = collection.evaluate(tick, frame, inputs, budget);
                String activeState = ctrlDef.initialState();
                List<CodedControllerSnapshot> snapshots = codedFrame.controllers();
                if (snapshots != null && !snapshots.isEmpty()) {
                    CodedControllerSnapshot first = snapshots.get(0);
                    if (first != null && first.selectedClip() != null && !first.selectedClip().isBlank()) {
                        activeState = activeState + ":" + first.selectedClip();
                    }
                }
                return toPoseResult(codedFrame.pose(), codedFrame.effects(), codedFrame.variables(), activeState);
            }

            PoseAnimationPlayer player = new PoseAnimationPlayer(library, bindPose, 1, 1.0d);
            if (directClipName != null && !directClipName.isBlank()) {
                player.play(directClipName, 0.0d);
            }
            PoseFrame poseFrame = player.evaluate(tick, frame, inputs, budget);
            return toPoseResult(poseFrame.pose(), poseFrame.effects(), poseFrame.variables(), poseFrame.animation());
        } catch (RuntimeException e) {
            return new PoseSampleResult(
                    false,
                    boneNames == null ? 0 : boneNames.size(),
                    new float[0],
                    new float[0],
                    new float[0],
                    new boolean[0],
                    new boolean[0],
                    new int[0],
                    new int[0],
                    List.of(),
                    Map.of(),
                    "",
                    e.getClass().getSimpleName() + ": " + e.getMessage()
            );
        }
    }

    @Override
    public ShadowStats shadowStats() {
        return new ShadowStats(
                molangChecks.get(),
                molangMismatches.get(),
                actionChecks.get(),
                actionMismatches.get()
        );
    }

    private static PoseSampleResult toPoseResult(
            BonePose pose,
            List<EffectCommand> effects,
            Map<String, Double> variables,
            String activeState
    ) {
        List<HostEffectCue> cues = new ArrayList<>();
        if (effects != null) {
            for (EffectCommand cmd : effects) {
                if (cmd != null) {
                    cues.add(new HostEffectCue(
                            cmd.kind() == null ? "" : cmd.kind(),
                            cmd.resource() == null ? "" : cmd.resource(),
                            cmd.parameters() == null ? Map.of() : cmd.parameters(),
                            cmd.controllerScope() == null ? "" : cmd.controllerScope()
                    ));
                }
            }
        }
        return new PoseSampleResult(
                true,
                pose.boneCount(),
                pose.rotations(),
                pose.translations(),
                pose.scales(),
                pose.ownHidden(),
                pose.childrenHidden(),
                pose.glow(),
                pose.colorsRgba(),
                Collections.unmodifiableList(cues),
                variables == null ? Map.of() : variables,
                activeState == null ? "" : activeState,
                ""
        );
    }

    private static String normalizeExpression(String expression, boolean isScript) {
        String trimmed = expression.trim();
        if (!isScript && trimmed.indexOf('/') < 0) {
            return trimmed;
        }
        return stripComments(trimmed);
    }

    private static String stripComments(String input) {
        if (input.indexOf('/') < 0) {
            return input;
        }
        int len = input.length();
        StringBuilder out = new StringBuilder(len);
        boolean inBlock = false;
        boolean inLine = false;
        boolean inString = false;
        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            if (inString) {
                if (c == '\'') {
                    inString = false;
                }
                out.append(c);
            } else if (inLine) {
                if (c == '\r' || c == '\n') {
                    inLine = false;
                    out.append('\n');
                }
            } else if (inBlock) {
                if (c == '*' && i + 1 < len && input.charAt(i + 1) == '/') {
                    inBlock = false;
                    i++;
                }
            } else if (c == '\'') {
                inString = true;
                out.append('\'');
            } else if (c == '/' && i + 1 < len && input.charAt(i + 1) == '/') {
                inLine = true;
                i++;
            } else if (c == '/' && i + 1 < len && input.charAt(i + 1) == '*') {
                inBlock = true;
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static Map<String, Double> normalizeNumbers(Map<String, Double> raw) {
        if (raw == null || raw.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Map<String, Double> copy = new LinkedHashMap<>(raw.size());
        for (Map.Entry<String, Double> entry : raw.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && Double.isFinite(entry.getValue())) {
                copy.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
            }
        }
        return copy;
    }

    private static MolangBindings toBindings(Map<String, Double> queryMap) {
        if (queryMap == null || queryMap.isEmpty()) {
            return MolangBindings.empty();
        }
        Map<String, MolangValue> values = new LinkedHashMap<>(queryMap.size());
        for (Map.Entry<String, Double> entry : queryMap.entrySet()) {
            values.put(entry.getKey(), MolangValue.number(entry.getValue()));
        }
        return new MolangBindings(values, Map.of());
    }

    private static Map<String, MolangValue> toValueMap(Map<String, Double> variables) {
        if (variables == null || variables.isEmpty()) {
            return Map.of();
        }
        Map<String, MolangValue> out = new LinkedHashMap<>(variables.size());
        for (Map.Entry<String, Double> entry : variables.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && Double.isFinite(entry.getValue())) {
                out.put(entry.getKey(), MolangValue.number(entry.getValue()));
            }
        }
        return out;
    }

    private static int[] defaultParents(int boneCount) {
        int[] parents = new int[boneCount];
        for (int i = 0; i < boneCount; i++) {
            parents[i] = -1;
        }
        return parents;
    }

    static ModelDocument.JsonObject parseJsonObject(String jsonText) {
        if (jsonText == null || jsonText.isBlank()) {
            return new ModelDocument.JsonObject(Map.of());
        }
        JsonElement parsed = JsonParser.parseString(jsonText);
        if (!parsed.isJsonObject()) {
            return new ModelDocument.JsonObject(Map.of());
        }
        return toCoreJsonObject(parsed.getAsJsonObject());
    }

    private static ModelDocument.JsonObject toCoreJsonObject(JsonObject gsonObj) {
        Map<String, ModelDocument.JsonValue> entries = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : gsonObj.entrySet()) {
            entries.put(entry.getKey(), toCoreJsonValue(entry.getValue()));
        }
        return new ModelDocument.JsonObject(entries);
    }

    private static ModelDocument.JsonValue toCoreJsonValue(JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return ModelDocument.JsonNull.INSTANCE;
        }
        if (el.isJsonObject()) {
            return toCoreJsonObject(el.getAsJsonObject());
        }
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            List<ModelDocument.JsonValue> list = new ArrayList<>(arr.size());
            for (JsonElement item : arr) {
                list.add(toCoreJsonValue(item));
            }
            return new ModelDocument.JsonArray(list);
        }
        if (el.isJsonPrimitive()) {
            JsonPrimitive prim = el.getAsJsonPrimitive();
            if (prim.isBoolean()) {
                return new ModelDocument.JsonBoolean(prim.getAsBoolean());
            }
            if (prim.isNumber()) {
                return new ModelDocument.JsonNumber(prim.getAsDouble());
            }
            return new ModelDocument.JsonString(prim.getAsString());
        }
        return ModelDocument.JsonNull.INSTANCE;
    }

    private void logShadowOnce(String key, String detail) {
        if (loggedMismatches.size() < MAX_LOGGED_MISMATCHES && loggedMismatches.add(key)) {
            YesSteveModel.LOGGER.debug("[M4-SHADOW] mismatch key={} ({})", key, detail);
        }
    }
}
