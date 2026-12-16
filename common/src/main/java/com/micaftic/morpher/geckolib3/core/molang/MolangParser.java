package com.micaftic.morpher.geckolib3.core.molang;

import com.micaftic.morpher.YesSteveModel;
import com.micaftic.morpher.client.renderer.AnimationDebugOverlay;
import com.micaftic.morpher.core.model.AnimationRuntimePort;
import com.micaftic.morpher.core.model.CoreMigrationMode;
import com.micaftic.morpher.geckolib3.core.molang.binding.PrimaryBinding;
import com.micaftic.morpher.geckolib3.core.molang.value.IValue;
import com.micaftic.morpher.geckolib3.core.molang.value.FloatValue;
import com.micaftic.morpher.geckolib3.core.molang.value.MolangValue;
import com.micaftic.morpher.molang.MolangEngine;
import com.micaftic.morpher.molang.parser.ParseException;
import com.micaftic.morpher.spmcore.SpmCoreHostRuntime;
import com.micaftic.morpher.util.log.ChatLogger;
import net.minecraft.network.chat.Component;

import java.util.Map;

public class MolangParser {

    private final MolangEngine engine;

    private final PrimaryBinding primaryBinding;

    public MolangParser(Map<String, Object> map) {
        this.primaryBinding = new PrimaryBinding(map);
        this.engine = MolangEngine.fromCustomBinding(this.primaryBinding);
    }

    @SuppressWarnings("unused")
    public IValue parseExpression(String molangExpression, boolean isScript) {
        try {
            return parseExpressionUnsafe(molangExpression, isScript);
        } catch (Exception e) {
            if (AnimationDebugOverlay.isDebugActive()) {
                YesSteveModel.LOGGER.error("Failed to parse molang expression: {}\n{}", e.getMessage(), molangExpression);
                ChatLogger.INSTANCE.logComponent(Component.translatable("error.foxmodelloader.parse_molang_exp").append(e.getMessage()).append("\n----------------------\n").append(molangExpression.replace("\r\n", "\n").replace("\r", "\n")).append("\n----------------------"));
            } else {
                YesSteveModel.LOGGER.debug("Failed to parse molang expression: {}\n{}", e.getMessage(), molangExpression);
            }
            return FloatValue.ZERO;
        }
    }

    public IValue parseExpressionUnsafe(String molangExpression, boolean isScript) throws ParseException {
        MolangValue value = new MolangValue(this.engine.parse(isScript ? stripComments(molangExpression) : molangExpression), isScript);
        this.primaryBinding.dispose();
        return value;
    }

    private static String stripComments(String input) {
        // 没有 / 直接返回
        if (input.indexOf('/') < 0) {
            return input;
        }

        final int len = input.length();
        StringBuilder resultBuilder = new StringBuilder(len);
        boolean inBlockComment = false;
        boolean inLineComment = false;
        boolean inStringLiteral = false;

        for (int i = 0; i < len; i++) {
            char currentChar = input.charAt(i);

            if (inStringLiteral) {
                if (currentChar == '\'') {
                    inStringLiteral = false;
                }
                resultBuilder.append(currentChar);

            } else if (inLineComment) {
                if (currentChar == '\r' || currentChar == '\n') {
                    inLineComment = false;
                    resultBuilder.append('\n');
                }

            } else if (inBlockComment) {
                if (currentChar == '*' && i + 1 < len) {
                    char nextChar = input.charAt(i + 1);
                    if (nextChar == '/') {
                        inBlockComment = false;
                        i++;
                    }
                }

            } else if (currentChar == '\'') {
                inStringLiteral = true;
                resultBuilder.append('\'');

            } else {
                if (currentChar == '/' && i + 1 < len) {
                    char nextChar = input.charAt(i + 1);

                    if (nextChar == '/') {
                        inLineComment = true;
                        i++;
                        continue;
                    }

                    if (nextChar == '*') {
                        inBlockComment = true;
                        i++;
                        continue;
                    }
                }

                resultBuilder.append(currentChar);
            }
        }

        return resultBuilder.toString();
    }

    public AnimationRuntimePort.MolangEvalResult evaluateScalarWithGate(
            String molangExpression,
            boolean isScript,
            Map<String, Double> queries,
            Map<String, Double> variables
    ) {
        if (CoreMigrationMode.animationMode() == CoreMigrationMode.LEGACY) {
            try {
                IValue value = parseExpressionUnsafe(molangExpression, isScript);
                return new AnimationRuntimePort.MolangEvalResult(
                        true,
                        value.evalAsFloat(com.micaftic.morpher.molang.runtime.ExpressionEvaluator.evaluator()),
                        variables == null ? Map.of() : variables,
                        "");
            } catch (Exception e) {
                return new AnimationRuntimePort.MolangEvalResult(false, 0.0d, Map.of(), e.getMessage());
            }
        }
        AnimationRuntimePort.MolangEvalResult core = SpmCoreHostRuntime.animationPort()
                .evaluateMolang(molangExpression, isScript, queries, variables);
        if (CoreMigrationMode.animationMode() == CoreMigrationMode.SHADOW) {
            try {
                IValue legacy = parseExpressionUnsafe(molangExpression, isScript);
                double legacyVal = legacy.evalAsFloat(com.micaftic.morpher.molang.runtime.ExpressionEvaluator.evaluator());
                SpmCoreHostRuntime.animationPort().verifyMolangShadowMatch(
                        molangExpression, isScript, legacyVal, queries, variables);
                return new AnimationRuntimePort.MolangEvalResult(true, legacyVal, variables == null ? Map.of() : variables, "");
            } catch (Exception ignored) {
                return core;
            }
        }
        return core;
    }

    public IValue toFloatValue(double d) {
        return new FloatValue((float) d);
    }

    public void reset() {
        this.primaryBinding.reset();
    }
}