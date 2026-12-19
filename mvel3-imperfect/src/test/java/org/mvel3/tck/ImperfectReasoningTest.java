package org.mvel3.tck;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.imperfect.Probability;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for imperfect reasoning value types.
 *
 * Theme: a medical diagnosis system evaluates symptom probabilities
 * and expert certainty factors to recommend treatments.
 */
public class ImperfectReasoningTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.Probability");
        imports.add("org.mvel3.imperfect.CertaintyFactor");
        return imports;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> PROB_TYPES = Map.of(
        "pFault", Type.type(Probability.class),
        "pSymptom", Type.type(Probability.class)
    );

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> CF_TYPES = Map.of(
        "cf1", Type.type(CertaintyFactor.class),
        "cf2", Type.type(CertaintyFactor.class)
    );

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityAnd_jointProbability(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault && pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityOr_unionProbability(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault || pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.98, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityNot_complement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        Probability result = (Probability) eval(mode,
            "!pFault", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.2, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityMultiply_synonymForAnd(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Probability result = (Probability) eval(mode,
            "pFault * pSymptom", PROB_TYPES, vars);
        assertThat(result.value()).isCloseTo(0.72, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void probabilityComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("pFault", new Probability(0.8));
        vars.put("pSymptom", new Probability(0.9));
        Assertions.assertThat(eval(mode, "pFault < pSymptom", PROB_TYPES, vars)).isEqualTo(true);
        Assertions.assertThat(eval(mode, "pFault > pSymptom", PROB_TYPES, vars)).isEqualTo(false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorAnd_conjunction(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "cf1 && cf2", CF_TYPES, vars);
        assertThat(result.cf()).isEqualTo(0.5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorOr_disjunction(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "cf1 || cf2", CF_TYPES, vars);
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorNot_negation(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        CertaintyFactor result = (CertaintyFactor) eval(mode,
            "!cf1", CF_TYPES, vars);
        assertThat(result.cf()).isCloseTo(-0.7, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void certaintyFactorComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("cf1", new CertaintyFactor(0.7));
        vars.put("cf2", new CertaintyFactor(0.5));
        Assertions.assertThat(eval(mode, "cf1 > cf2", CF_TYPES, vars)).isEqualTo(true);
    }
}
