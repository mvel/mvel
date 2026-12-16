package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.EpistemicState;
import org.mvel3.imperfect.EpistemicStateCombine;
import org.mvel3.imperfect.ImperfectDiscount;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for EpistemicState — epistemic classification of property knowledge status.
 *
 * Theme: a medical diagnostic triage system tracks how well it knows each
 * patient property. notKnown drives goal seeking (find missing data),
 * unknowable signals acceptance (privacy/regulatory), ambiguous triggers
 * resolution (contradictory evidence).
 */
public class EpistemicStateTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.EpistemicState");
        return imports;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> EP_TYPES = Map.of(
        "ep", Type.type(EpistemicState.class)
    );

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> TWO_EP_TYPES = Map.of(
        "ep1", Type.type(EpistemicState.class),
        "ep2", Type.type(EpistemicState.class)
    );

    // --- Goal seeking lifecycle: seek then establish ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void seekThenEstablish_notKnownDropsBelowThreshold(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep1", EpistemicState.vacuous());
        vars.put("ep2", EpistemicState.known(0.8));
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.combine(ep1, ep2)", TWO_EP_TYPES, vars);
        assertThat(result.known()).isCloseTo(0.8, within(0.001));
        assertThat(result.notKnown()).isCloseTo(0.2, within(0.001));
    }

    // --- Accept unknowable: privacy regulation ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void acceptUnknowable_ssnMarkedAsPrivate(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.unknowable(1.0));
        double notKnown = (double) eval(mode, "ep.notKnown()", EP_TYPES, vars);
        double unknowable = (double) eval(mode, "ep.unknowable()", EP_TYPES, vars);
        assertThat(notKnown).isCloseTo(0.0, within(1e-10));
        assertThat(unknowable).isEqualTo(1.0);
    }

    // --- Resolve ambiguity: contradictory sources ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void resolveAmbiguity_contradictorySourcesRaiseAmbiguous(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep1", EpistemicState.known(0.6));
        vars.put("ep2", EpistemicState.ambiguous(0.6));
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.combine(ep1, ep2)", TWO_EP_TYPES, vars);
        assertThat(result.ambiguous()).isGreaterThan(0.0);
        assertThat(result.notKnown()).isLessThan(Math.min(0.4, 0.4));
    }

    // --- Component access for rule conditions ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void componentAccess_knownAccessible(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.of(0.7, 0.1, 0.15, 0.05));
        double known = (double) eval(mode, "ep.known()", EP_TYPES, vars);
        assertThat(known).isEqualTo(0.7);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void componentAccess_notKnownAccessible(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.of(0.7, 0.1, 0.15, 0.05));
        double notKnown = (double) eval(mode, "ep.notKnown()", EP_TYPES, vars);
        assertThat(notKnown).isEqualTo(0.15);
    }

    // --- toCrisp marginalization ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toCrisp_returnsKnownForThresholdComparison(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ep", EpistemicState.known(0.7));
        boolean aboveThreshold = (boolean) eval(mode,
            "ep.toCrisp() > 0.5", EP_TYPES, vars);
        assertThat(aboveThreshold).isTrue();
    }

    // --- Multi-source convergence with discount ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiSourceConvergence_discountThenCombine(ExecutionMode mode) {
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        var symptoms = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var imaging = EpistemicState.discount(EpistemicState.known(0.9), 0.9);

        var step1 = EpistemicState.combine(labResult, symptoms);
        var result = EpistemicState.combine(step1, imaging);

        assertThat(result.known()).isGreaterThan(0.5);
        assertThat(result.notKnown()).isLessThan(0.2);
        assertThat(result.known() + result.ambiguous()
                 + result.notKnown() + result.unknowable())
            .isCloseTo(1.0, within(1e-10));
    }

    // --- Convenience factories ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void knownFactory_via_mvel(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.known(0.8)", new HashMap<>());
        assertThat(result.known()).isEqualTo(0.8);
        assertThat(result.notKnown()).isCloseTo(0.2, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void vacuousFactory_via_mvel(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.vacuous()", new HashMap<>());
        assertThat(result.notKnown()).isEqualTo(1.0);
    }
}
