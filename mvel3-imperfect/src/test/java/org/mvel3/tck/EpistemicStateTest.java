package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.EpistemicState;
import org.mvel3.imperfect.EpistemicStateCombine;
import org.mvel3.imperfect.ImperfectDiscount;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK for EpistemicState — epistemic classification of property knowledge status.
 *
 * Theme: emergency department triage. A patient arrives with unknown history.
 * The system tracks how well it knows each clinical property (diagnosis, allergies,
 * medication history). notKnown drives goal seeking — the system actively requests
 * lab work, imaging, or patient records to fill knowledge gaps. unknowable marks
 * fields that cannot be obtained (privacy, patient incapacitated). ambiguous flags
 * contradictory sources that need clinical resolution.
 *
 * The tests tell a progressive story:
 *   1. Patient arrives — everything is vacuous (notKnown=1.0, seek all)
 *   2. Lab result arrives — diagnosis becomes partially known, goal seeking reduces
 *   3. Second opinion contradicts — ambiguity rises, resolution needed
 *   4. Imaging confirms — diagnosis established, goal seeking stops
 *   5. SSN is unknowable — no goal generated, field accepted as absent
 *   6. Source reliability matters — discount unreliable sources toward vacuous
 */
public class EpistemicStateTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.EpistemicState");
        return imports;
    }

    private static final Set<String> EP_IMPORTS = Set.of(
        "org.mvel3.imperfect.EpistemicState");

    // -----------------------------------------------------------------------
    // 1. Patient arrives — vacuous state means "seek everything"
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void patientArrives_diagnosisUnknown_goalSeekingActive(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("diagnosis", EpistemicState.vacuous());
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of("diagnosis", Type.type(EpistemicState.class));

        double notKnown = (double) eval(mode, "diagnosis.notKnown()", types, vars);
        assertThat(notKnown).isEqualTo(1.0);

        boolean shouldSeek = (boolean) eval(mode, "diagnosis.notKnown() > 0.3", types, vars);
        assertThat(shouldSeek).as("Vacuous state should trigger goal seeking").isTrue();
    }

    // -----------------------------------------------------------------------
    // 2. Lab result arrives — combine reduces uncertainty
    // -----------------------------------------------------------------------

    @Test
    void labResultArrives_combineReducesUncertainty_compiled() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "diagnosis", Type.type(EpistemicState.class),
            "labResult", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<EpistemicState>out(EpistemicState.class)
            .expression("diagnosis ~combine labResult")
            .imports(EP_IMPORTS)
            .addOperator(EpistemicStateCombine.class)
            .compile();

        var diagnosis = EpistemicState.vacuous();
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);

        EpistemicState afterLab = evaluator.eval(
            Map.of("diagnosis", diagnosis, "labResult", labResult));

        assertThat(afterLab.known()).as("Lab evidence should establish partial knowledge")
            .isGreaterThan(0.4);
        assertThat(afterLab.notKnown()).as("Uncertainty should decrease after lab result")
            .isLessThan(1.0);
        assertThat(afterLab.known() + afterLab.ambiguous()
                 + afterLab.notKnown() + afterLab.unknowable())
            .as("Components must still sum to 1.0")
            .isCloseTo(1.0, within(1e-10));
    }

    @Test
    void labResultArrives_combineViaMethodCall_interpreted() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "diagnosis", Type.type(EpistemicState.class),
            "labResult", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<EpistemicState>out(EpistemicState.class)
            .expression("EpistemicState.combine(diagnosis, labResult)")
            .imports(EP_IMPORTS)
            .interpreted()
            .compile();

        var diagnosis = EpistemicState.vacuous();
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);

        EpistemicState afterLab = evaluator.eval(
            Map.of("diagnosis", diagnosis, "labResult", labResult));

        assertThat(afterLab.known()).isGreaterThan(0.4);
        assertThat(afterLab.notKnown()).isLessThan(1.0);
    }

    // -----------------------------------------------------------------------
    // 3. Second opinion contradicts — ambiguity rises
    // -----------------------------------------------------------------------

    @Test
    void secondOpinionContradicts_ambiguityRises_compiled() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "afterLab", Type.type(EpistemicState.class),
            "clinicalOpinion", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<EpistemicState>out(EpistemicState.class)
            .expression("afterLab ~combine clinicalOpinion")
            .imports(EP_IMPORTS)
            .addOperator(EpistemicStateCombine.class)
            .compile();

        var afterLab = EpistemicState.of(0.5, 0.0, 0.5, 0.0);
        var clinicalOpinion = EpistemicState.of(0.1, 0.6, 0.3, 0.0);

        EpistemicState afterOpinion = evaluator.eval(
            Map.of("afterLab", afterLab, "clinicalOpinion", clinicalOpinion));

        assertThat(afterOpinion.ambiguous())
            .as("Contradictory source should raise ambiguity — trigger resolution")
            .isGreaterThan(0.0);
        assertThat(afterOpinion.notKnown())
            .as("Combined uncertainty should decrease even with contradiction")
            .isLessThan(Math.min(afterLab.notKnown(), clinicalOpinion.notKnown()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void secondOpinionContradicts_ambiguityRises_dualMode(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("afterLab", EpistemicState.of(0.5, 0.0, 0.5, 0.0));
        vars.put("clinicalOpinion", EpistemicState.of(0.1, 0.6, 0.3, 0.0));
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "afterLab", Type.type(EpistemicState.class),
            "clinicalOpinion", Type.type(EpistemicState.class));

        EpistemicState afterOpinion = (EpistemicState) eval(mode,
            "EpistemicState.combine(afterLab, clinicalOpinion)", types, vars);

        assertThat(afterOpinion.ambiguous())
            .as("Contradictory source should raise ambiguity")
            .isGreaterThan(0.0);
    }

    // -----------------------------------------------------------------------
    // 4. Imaging confirms — diagnosis established, goal seeking stops
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void imagingConfirms_diagnosisEstablished_goalSeekingStops(ExecutionMode mode) {
        var afterConflict = EpistemicState.of(0.3, 0.3, 0.25, 0.15);
        var imagingResult = EpistemicState.discount(EpistemicState.known(0.9), 0.9);
        var resolved = EpistemicState.combine(afterConflict, imagingResult);

        var vars = new HashMap<String, Object>();
        vars.put("diagnosis", resolved);
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of("diagnosis", Type.type(EpistemicState.class));

        boolean shouldSeek = (boolean) eval(mode,
            "diagnosis.notKnown() > 0.3", types, vars);
        assertThat(shouldSeek)
            .as("After strong imaging confirmation, goal seeking should stop")
            .isFalse();

        boolean isEstablished = (boolean) eval(mode,
            "diagnosis.toCrisp() > 0.5", types, vars);
        assertThat(isEstablished)
            .as("Diagnosis should now be established (known > 0.5)")
            .isTrue();
    }

    // -----------------------------------------------------------------------
    // 5. SSN is unknowable — privacy regulation, no goal generated
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void ssnUnknowable_privacyRegulation_noGoalGenerated(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("ssn", EpistemicState.unknowable(1.0));
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of("ssn", Type.type(EpistemicState.class));

        boolean shouldSeek = (boolean) eval(mode,
            "ssn.notKnown() > 0.3", types, vars);
        assertThat(shouldSeek)
            .as("Unknowable field should NOT trigger goal seeking (notKnown=0)")
            .isFalse();

        boolean shouldAccept = (boolean) eval(mode,
            "ssn.unknowable() > 0.5", types, vars);
        assertThat(shouldAccept)
            .as("System should accept absence for unknowable fields")
            .isTrue();
    }

    // -----------------------------------------------------------------------
    // 6. Source reliability — discount unreliable triage nurse assessment
    // -----------------------------------------------------------------------

    @Test
    void discountUnreliableSource_compiled() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "nurseAssessment", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Object>out(Object.class)
            .expression("nurseAssessment ~discount 0.5")
            .imports(EP_IMPORTS)
            .addOperator(ImperfectDiscount.class)
            .compile();

        var nurseAssessment = EpistemicState.known(0.8);
        EpistemicState discounted = (EpistemicState) evaluator.eval(
            Map.of("nurseAssessment", nurseAssessment));

        assertThat(discounted.known()).as("Discounted known should be half")
            .isCloseTo(0.4, within(1e-10));
        assertThat(discounted.notKnown())
            .as("Uncertainty should increase after discounting — seek confirmation")
            .isCloseTo(0.6, within(1e-10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void discountViaMethodCall_dualMode(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("nurseAssessment", EpistemicState.known(0.8));
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "nurseAssessment", Type.type(EpistemicState.class));

        EpistemicState discounted = (EpistemicState) eval(mode,
            "EpistemicState.discount(nurseAssessment, 0.5)", types, vars);

        assertThat(discounted.known()).isCloseTo(0.4, within(1e-10));
        assertThat(discounted.notKnown()).isCloseTo(0.6, within(1e-10));
    }

    // -----------------------------------------------------------------------
    // 7. Full triage pipeline — discount + combine chain through MVEL
    // -----------------------------------------------------------------------

    @Test
    void fullTriagePipeline_threeSourcesConverge_compiled() {
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        var symptoms = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var imaging = EpistemicState.discount(EpistemicState.known(0.9), 0.9);

        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "labResult", Type.type(EpistemicState.class),
            "symptoms", Type.type(EpistemicState.class),
            "imaging", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<EpistemicState>out(EpistemicState.class)
            .expression("(labResult ~combine symptoms) ~combine imaging")
            .imports(EP_IMPORTS)
            .addOperator(EpistemicStateCombine.class)
            .compile();

        EpistemicState triageResult = evaluator.eval(
            Map.of("labResult", labResult, "symptoms", symptoms, "imaging", imaging));

        assertThat(triageResult.known())
            .as("Three converging sources should strongly establish diagnosis")
            .isGreaterThan(0.5);
        assertThat(triageResult.notKnown())
            .as("Uncertainty should be low after three sources")
            .isLessThan(0.15);
        assertThat(triageResult.known() + triageResult.ambiguous()
                 + triageResult.notKnown() + triageResult.unknowable())
            .isCloseTo(1.0, within(1e-10));
    }

    // -----------------------------------------------------------------------
    // 8. Convenience factories through MVEL expressions
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void knownFactory_createsPartiallyKnownState(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.known(0.8)", new HashMap<>());
        assertThat(result.known()).isEqualTo(0.8);
        assertThat(result.notKnown()).isCloseTo(0.2, within(1e-10));
        assertThat(result.ambiguous()).isEqualTo(0.0);
        assertThat(result.unknowable()).isEqualTo(0.0);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void vacuousFactory_createsFullyUnknownState(ExecutionMode mode) {
        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.vacuous()", new HashMap<>());
        assertThat(result.notKnown()).isEqualTo(1.0);
        assertThat(result.known()).isEqualTo(0.0);
    }

    // -----------------------------------------------------------------------
    // 9. CBF identity — combining with vacuous preserves the assessment
    // -----------------------------------------------------------------------

    @Test
    void combineWithVacuous_preservesAssessment_compiled() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "assessment", Type.type(EpistemicState.class),
            "noInfo", Type.type(EpistemicState.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<EpistemicState>out(EpistemicState.class)
            .expression("assessment ~combine noInfo")
            .imports(EP_IMPORTS)
            .addOperator(EpistemicStateCombine.class)
            .compile();

        var assessment = EpistemicState.of(0.6, 0.1, 0.2, 0.1);
        EpistemicState result = evaluator.eval(
            Map.of("assessment", assessment, "noInfo", EpistemicState.vacuous()));

        assertThat(result.known()).as("CBF identity: known unchanged")
            .isCloseTo(0.6, within(1e-6));
        assertThat(result.ambiguous()).as("CBF identity: ambiguous unchanged")
            .isCloseTo(0.1, within(1e-6));
        assertThat(result.notKnown()).as("CBF identity: notKnown unchanged")
            .isCloseTo(0.2, within(1e-6));
        assertThat(result.unknowable()).as("CBF identity: unknowable unchanged")
            .isCloseTo(0.1, within(1e-6));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void combineWithVacuous_preservesAssessment_dualMode(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("assessment", EpistemicState.of(0.6, 0.1, 0.2, 0.1));
        vars.put("noInfo", EpistemicState.vacuous());
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "assessment", Type.type(EpistemicState.class),
            "noInfo", Type.type(EpistemicState.class));

        EpistemicState result = (EpistemicState) eval(mode,
            "EpistemicState.combine(assessment, noInfo)", types, vars);

        assertThat(result.known()).as("CBF identity: known unchanged")
            .isCloseTo(0.6, within(1e-6));
        assertThat(result.unknowable()).as("CBF identity: unknowable unchanged")
            .isCloseTo(0.1, within(1e-6));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void fullTriagePipeline_threeSourcesConverge_dualMode(ExecutionMode mode) {
        var labResult = EpistemicState.discount(EpistemicState.known(0.8), 0.7);
        var symptoms = EpistemicState.discount(
            EpistemicState.of(0.5, 0.3, 0.2, 0.0), 0.5);
        var imaging = EpistemicState.discount(EpistemicState.known(0.9), 0.9);

        var step1 = EpistemicState.combine(labResult, symptoms);
        var result = EpistemicState.combine(step1, imaging);

        var vars = new HashMap<String, Object>();
        vars.put("triageResult", result);
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
            "triageResult", Type.type(EpistemicState.class));

        boolean established = (boolean) eval(mode,
            "triageResult.toCrisp() > 0.5", types, vars);
        assertThat(established)
            .as("Three converging sources should strongly establish diagnosis")
            .isTrue();

        boolean lowUncertainty = (boolean) eval(mode,
            "triageResult.notKnown() < 0.15", types, vars);
        assertThat(lowUncertainty)
            .as("Uncertainty should be low after three sources")
            .isTrue();
    }

    // -----------------------------------------------------------------------
    // 10. toCrisp — marginalization for threshold comparison
    // -----------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void toCrisp_enablesNumericThresholdComparison(ExecutionMode mode) {
        var vars = new HashMap<String, Object>();
        vars.put("diagnosis", EpistemicState.known(0.7));
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of("diagnosis", Type.type(EpistemicState.class));

        boolean confident = (boolean) eval(mode,
            "diagnosis.toCrisp() > 0.5", types, vars);
        assertThat(confident).as("70% known should pass a 50% confidence threshold").isTrue();

        vars.put("diagnosis", EpistemicState.known(0.3));
        boolean notConfident = (boolean) eval(mode,
            "diagnosis.toCrisp() > 0.5", types, vars);
        assertThat(notConfident).as("30% known should NOT pass a 50% threshold").isFalse();
    }

    // -----------------------------------------------------------------------
    // 11. Cross-type safety — type mismatches produce compile errors
    // -----------------------------------------------------------------------

    @Test
    void combine_crossType_epistemicWithProbability_failsToCompile() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
                "ep", Type.type(EpistemicState.class),
                "prob", Type.type(org.mvel3.imperfect.Probability.class));
        assertThatThrownBy(() ->
                                   MVEL.<Object>map(Declaration.from(types))
                                       .<Object>out(Object.class)
                                       .expression("ep ~combine prob")
                                       .imports(Set.of(
                                               "org.mvel3.imperfect.EpistemicState",
                                               "org.mvel3.imperfect.Probability"))
                                       .addOperator(EpistemicStateCombine.class)
                                       .compile()
                          ).as("~combine between EpistemicState and Probability should fail — type mismatch")
                .isInstanceOf(org.mvel3.MVELCompilationException.class);
    }

    @Test
    void logicalAnd_onImperfectTypes_failsToCompile() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Map<String, Type<?>> types = Map.of(
                "ep1", Type.type(EpistemicState.class),
                "ep2", Type.type(EpistemicState.class));
        assertThatThrownBy(() ->
                                   MVEL.<Object>map(Declaration.from(types))
                                       .<Object>out(Object.class)
                                       .expression("ep1 && ep2")
                                       .imports(EP_IMPORTS)
                                       .compile()
                          ).as("&& on non-boolean EpistemicState operands should fail to compile")
                .isInstanceOf(org.mvel3.MVELCompilationException.class);
    }


}
