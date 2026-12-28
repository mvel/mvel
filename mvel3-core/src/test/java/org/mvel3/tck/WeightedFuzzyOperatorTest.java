package org.mvel3.tck;

import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mvel3.Mode;
import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.fuzzy.BlendOperator;
import org.mvel3.imperfect.fuzzy.CompensatoryAndOperator;
import org.mvel3.imperfect.fuzzy.FuzzyValue;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Compiled-mode expression tests for weighted fuzzy operators.
 * Verifies named infix syntax dispatches through the operator infrastructure.
 */
public class WeightedFuzzyOperatorTest {

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final java.util.Map<String, Type<?>> TYPES = Map.of(
            "a", Type.type(FuzzyValue.class),
            "b", Type.type(FuzzyValue.class));

    private Set<String> imports() {
        Set<String> imports = new HashSet<>();
        imports.add("org.mvel3.imperfect.fuzzy.FuzzyValue");
        imports.add("org.mvel3.imperfect.fuzzy.BlendOperator");
        imports.add("org.mvel3.imperfect.fuzzy.CompensatoryAndOperator");
        return imports;
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void blend_expression(Mode mode) {
        Evaluator<Map<String, Object>, Void, FuzzyValue> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<FuzzyValue>out(FuzzyValue.class)
                    .expression("a blend(0.7) b")
                    .imports(imports())
                    .addOperator(BlendOperator.class)
                    .compile(mode);

        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.3, "cold");
        FuzzyValue result = evaluator.eval(Map.of("a", a, "b", b));

        // 0.7 * min(0.8,0.3) + 0.3 * max(0.8,0.3) = 0.7*0.3 + 0.3*0.8 = 0.45
        assertThat(result.degree()).isCloseTo(0.45, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void blend_withImportanceWeights_expression(Mode mode) {
        Evaluator<Map<String, Object>, Void, FuzzyValue> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<FuzzyValue>out(FuzzyValue.class)
                    .expression("a blend(1.0, 0.8, 0.2) b")
                    .imports(imports())
                    .addOperator(BlendOperator.class)
                    .compile(mode);

        var a = new FuzzyValue(0.6, "hot");
        var b = new FuzzyValue(0.9, "cold");
        FuzzyValue result = evaluator.eval(Map.of("a", a, "b", b));

        // dA = 0.8*0.6 + 0.2 = 0.68, dB = 0.2*0.9 + 0.8 = 0.98
        // blend(1.0) = min(0.68, 0.98) = 0.68
        assertThat(result.degree()).isCloseTo(0.68, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void cand_noArgs_expression(Mode mode) {
        Evaluator<Map<String, Object>, Void, FuzzyValue> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<FuzzyValue>out(FuzzyValue.class)
                    .expression("a cand b")
                    .imports(imports())
                    .addOperator(CompensatoryAndOperator.class)
                    .compile(mode);

        var a = new FuzzyValue(0.64, "hot");
        var b = new FuzzyValue(1.0, "cold");
        FuzzyValue result = evaluator.eval(Map.of("a", a, "b", b));

        // sqrt(0.64 * 1.0) = 0.8
        assertThat(result.degree()).isCloseTo(0.8, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void cand_withGamma_expression(Mode mode) {
        Evaluator<Map<String, Object>, Void, FuzzyValue> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<FuzzyValue>out(FuzzyValue.class)
                    .expression("a cand(1.0) b")
                    .imports(imports())
                    .addOperator(CompensatoryAndOperator.class)
                    .compile(mode);

        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.5, "cold");
        FuzzyValue result = evaluator.eval(Map.of("a", a, "b", b));

        // gamma=1.0: product = 0.4
        assertThat(result.degree()).isCloseTo(0.4, within(1e-10));
    }
}
