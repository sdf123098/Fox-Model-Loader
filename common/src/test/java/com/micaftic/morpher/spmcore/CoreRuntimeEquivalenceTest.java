package com.micaftic.morpher.spmcore;

import com.micaftic.morpher.client.animation.ControllerActionResolver;
import com.micaftic.morpher.client.animation.PlayerActionSnapshot;
import com.micaftic.morpher.client.animation.PlayerActionState;
import com.micaftic.morpher.core.model.AnimationRuntimePort;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.geckolib3.core.molang.MolangParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CoreRuntimeEquivalenceTest {

    @AfterEach
    void clearProperty() {
        System.clearProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY);
    }

    @Test
    void molangArithmeticConditionalsVariablesAndShadowMatch() {
        MolangParser legacyParser = new MolangParser(Map.of());
        Map<String, Double> queries = Map.of("query.anim_time", 2.0d, "query.is_moving", 1.0d);

        AnimationRuntimePort.MolangEvalResult arithmetic = SpmCoreHostRuntime.animationPort()
                .evaluateMolang("math.sin(0) + (query.is_moving ? 12.5 * 2 : 0)", false, queries, Map.of());
        assertTrue(arithmetic.success(), () -> arithmetic.error());
        assertEquals(25.0d, arithmetic.value(), 1.0e-6);

        AnimationRuntimePort.MolangEvalResult script = SpmCoreHostRuntime.animationPort()
                .evaluateMolang("// script comment\nv.speed = 3.0; return v.speed * 4.0;", true, queries, Map.of());
        assertTrue(script.success(), () -> script.error());
        assertEquals(12.0d, script.value(), 1.0e-6);
        assertEquals(12.0d,
                legacyParser.parseExpression("3 * 4", false)
                        .evalAsFloat(com.micaftic.morpher.molang.runtime.ExpressionEvaluator.evaluator()),
                1.0e-5);

        System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "SHADOW");
        AnimationRuntimePort.MolangEvalResult shadow = legacyParser.evaluateScalarWithGate("6 + 7", false, Map.of(), Map.of());
        assertEquals(13.0d, shadow.value(), 1.0e-6);
        assertTrue(SpmCoreHostRuntime.animationPort().shadowStats().molangMismatches() == 0);

        System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "CORE");
        AnimationRuntimePort.MolangEvalResult coreOnly = legacyParser.evaluateScalarWithGate("math.cos(0) * 9", false, Map.of(), Map.of());
        assertTrue(coreOnly.success(), () -> coreOnly.error());
        assertEquals(9.0d, coreOnly.value(), 1.0e-6);
    }

    @Test
    void locomotionResolverEquivalenceAcrossAllStatesAndModes() {
        PlayerActionSnapshot[] samples = new PlayerActionSnapshot[] {
                PlayerActionSnapshot.builder().riding(true).deadOrDying(true).build(),
                PlayerActionSnapshot.builder().deadOrDying(true).build(),
                PlayerActionSnapshot.builder().riptide(true).build(),
                PlayerActionSnapshot.builder().sleeping(true).build(),
                PlayerActionSnapshot.builder().swimming(true).build(),
                PlayerActionSnapshot.builder().swimmingPose(true).moving(true).build(),
                PlayerActionSnapshot.builder().swimmingPose(true).moving(false).build(),
                PlayerActionSnapshot.builder().onClimbable(true).verticalSpeed(0.1f).build(),
                PlayerActionSnapshot.builder().onClimbable(true).verticalSpeed(-0.1f).build(),
                PlayerActionSnapshot.builder().onClimbable(true).verticalSpeed(0.0f).build(),
                PlayerActionSnapshot.builder().elytraFlying(true).build(),
                PlayerActionSnapshot.builder().flying(true).build(),
                PlayerActionSnapshot.builder().inWater(true).onGround(false).build(),
                PlayerActionSnapshot.builder().attacked(true).onGround(true).build(),
                PlayerActionSnapshot.builder().onGround(false).inWater(false).build(),
                PlayerActionSnapshot.builder().onGround(true).crouching(true).moving(true).build(),
                PlayerActionSnapshot.builder().onGround(true).crouching(true).moving(false).build(),
                PlayerActionSnapshot.builder().onGround(true).sprinting(true).moving(true).build(),
                PlayerActionSnapshot.builder().onGround(true).moving(true).build(),
                PlayerActionSnapshot.builder().onGround(true).build()
        };

        for (PlayerActionSnapshot snapshot : samples) {
            System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "LEGACY");
            PlayerActionState legacy = ControllerActionResolver.resolveState(snapshot);

            System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "CORE");
            PlayerActionState core = ControllerActionResolver.resolveState(snapshot);

            assertEquals(legacy, core, () -> "Mismatch for snapshot " + snapshot);

            System.setProperty(CoreMigrationMode.ANIMATION_MODE_PROPERTY, "SHADOW");
            PlayerActionState shadow = ControllerActionResolver.resolveState(snapshot);
            assertEquals(legacy, shadow);
        }
        assertEquals(0L, SpmCoreHostRuntime.animationPort().shadowStats().actionMismatches());
    }

    @Test
    void poseLibraryControllerAndSoundEffectEvaluation() {
        String animationsJson = """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "wave": {
                      "loop": true,
                      "animation_length": 2.0,
                      "bones": {
                        "RightArm": {
                          "rotation": {
                            "0.0": [0, 0, 0],
                            "1.0": [90, 0, 0]
                          },
                          "position": [1, 2, 3],
                          "scale": [1, 1.5, 1]
                        }
                      },
                      "sound_effects": {
                        "0.0": { "effect": "ysm:wave_chime" }
                      }
                    }
                  }
                }
                """;
        String controllersJson = """
                {
                  "format_version": "1.10.0",
                  "animation_controllers": {
                    "controller.player.action": {
                      "initial_state": "idle",
                      "states": {
                        "idle": {
                          "animations": ["wave"],
                          "sound_effects": [
                            { "effect": "ysm:ctrl_enter" }
                          ]
                        }
                      }
                    }
                  }
                }
                """;

        AnimationRuntimePort.PoseSampleResult sample = SpmCoreHostRuntime.animationPort().evaluateClipAndControllers(
                List.of("Root", "RightArm"),
                new int[] { -1, 0 },
                new float[] { 0f, 0f, 0f, 0f, 12f, 0f },
                animationsJson,
                controllersJson,
                "controller.player.action",
                null,
                10L,
                1L,
                Map.of("query.anim_time", 0.5d),
                Map.of()
        );
        assertTrue(sample.success(), () -> sample.error());
        assertEquals(2, sample.boneCount());
        assertTrue(sample.activeState().startsWith("idle"), () -> sample.activeState());
        assertTrue(Math.abs(sample.rotations()[3]) > 0.0f || Math.abs(sample.scales()[4] - 1.5f) < 0.01f,
                "RightArm bone transform should be sampled by Core");
    }
}
