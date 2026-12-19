package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.ImperfectDiscount;
import org.mvel3.imperfect.MassFunction;
import org.mvel3.transpiler.context.Declaration;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class DempsterShaferTest {

    public enum Disease { FLU, COLD, ALLERGY }

    private static final Set<String> IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "org.mvel3.tck.DempsterShaferTest.Disease",
        "java.util.EnumSet");
    private static final Set<String> STATIC_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility",
        "org.mvel3.tck.DempsterShaferTest.Disease.*");

    // --- Sensor fusion: blood test + symptom analysis ---

    @Test
    void sensorFusion_combineTwoSources_beliefIncreasesForAgreedHypothesis() {
        Map<String, Type<?>> types = Map.of(
            "sensor1", Type.type(MassFunction.class),
            "sensor2", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<MassFunction>out(MassFunction.class)
            .expression("sensor1 + sensor2")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var s1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var s2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> combined = (MassFunction<Disease>) evaluator.eval(
            Map.of("sensor1", s1, "sensor2", s2));

        assertThat(combined.belief(Disease.FLU)).isGreaterThan(0.6);
        assertThat(combined.toHypothesis()).isEqualTo(Disease.FLU);
    }

    // --- Discounting unreliable sources ---

    @Test
    void sensorFusion_discountUnreliableSource() {
        Map<String, Type<?>> types = Map.of(
            "sensor", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Object>out(Object.class)
            .expression("sensor ~discount 0.5")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .addOperator(ImperfectDiscount.class)
            .compile();

        var sensor = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.8));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> discounted = (MassFunction<Disease>) (Object) evaluator.eval(
            Map.of("sensor", sensor));

        assertThat(discounted.belief(Disease.FLU)).isCloseTo(0.4, within(1e-6));
    }

    // --- Hash-tag queries ---

    @Test
    void hashTagBelief_querySpecificHypothesis() {
        Map<String, Type<?>> types = Map.of(
            "evidence", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("evidence#belief(Disease.FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("evidence", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void hashTagPlausibility_querySpecificHypothesis() {
        Map<String, Type<?>> types = Map.of(
            "evidence", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("evidence#plausibility(Disease.COLD)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        double result = evaluator.eval(Map.of("evidence", mf));
        assertThat(result).isCloseTo(0.4, within(1e-10));
    }

    // --- Combined pipeline: combine then query ---

    @Test
    void combineThenQuery_endToEnd() {
        Map<String, Type<?>> types = Map.of(
            "s1", Type.type(MassFunction.class),
            "s2", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("(s1 + s2)#belief(Disease.FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var s1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var s2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        double result = evaluator.eval(Map.of("s1", s1, "s2", s2));
        assertThat(result).isGreaterThan(0.6);
    }

    // --- Interpreted mode parity ---

    private static final Set<String> INTERPRETED_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "org.mvel3.tck.DempsterShaferTest.Disease",
        "org.mvel3.imperfect.MassFunction.add",
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility",
        "java.util.EnumSet");

    @Test
    void sensorFusion_combineTwoSources_interpreted() {
        Map<String, Type<?>> types = Map.of(
            "sensor1", Type.type(MassFunction.class),
            "sensor2", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<MassFunction>out(MassFunction.class)
            .expression("sensor1 + sensor2")
            .imports(INTERPRETED_IMPORTS)
            .interpreted()
            .compile();

        var s1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        var s2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> combined = (MassFunction<Disease>) evaluator.eval(
            Map.of("sensor1", s1, "sensor2", s2));

        assertThat(combined.belief(Disease.FLU)).isGreaterThan(0.6);
        assertThat(combined.toHypothesis()).isEqualTo(Disease.FLU);
    }


// --- Enum pipe operator: FLU|COLD → EnumSet.of(FLU, COLD) ---

    @Test
    void enumSetPipe_twoConstants_producesEnumSet() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("FLU|COLD")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        Object result = evaluator.eval(Map.of());
        assertThat(result).isEqualTo(EnumSet.of(Disease.FLU, Disease.COLD));
    }

    @Test
    void enumSetPipe_threeConstants_producesEnumSet() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("FLU|COLD|ALLERGY")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        Object result = evaluator.eval(Map.of());
        assertThat(result).isEqualTo(EnumSet.of(Disease.FLU, Disease.COLD, Disease.ALLERGY));
    }

    @Test
    void enumSetPipe_compoundBeliefQuery() {
        Map<String, Type<?>> types = Map.of(
                "evidence", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
                            .<Double>out(Double.class)
                            .expression("evidence.belief(FLU|COLD)")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        var mf = MassFunction.evidence(Map.of(
                EnumSet.of(Disease.FLU), 0.6,
                EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("evidence", mf));
        assertThat(result).isCloseTo(0.9, within(1e-10));
    }

    @Test
    void enumSetPipe_twoConstants_interpreted() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("Disease.FLU|Disease.COLD")
                            .imports(INTERPRETED_IMPORTS)
                            .interpreted()
                            .compile();

        Object result = evaluator.eval(Map.of());
        assertThat(result).isEqualTo(EnumSet.of(Disease.FLU, Disease.COLD));
    }

    @Test
    void enumSetPipe_threeConstants_interpreted() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("Disease.FLU|Disease.COLD|Disease.ALLERGY")
                            .imports(INTERPRETED_IMPORTS)
                            .interpreted()
                            .compile();

        Object result = evaluator.eval(Map.of());
        assertThat(result).isEqualTo(EnumSet.of(Disease.FLU, Disease.COLD, Disease.ALLERGY));
    }


// --- Inline MassFunction construction: evidence([FLU: 0.6, COLD|ALLERGY: 0.3]) ---

    @Test
    void inlineConstruction_evidenceWithMapLiteral_producesCorrectMassFunction() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("MassFunction.evidence([FLU: 0.6, COLD|ALLERGY: 0.3])")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> mf = (MassFunction<Disease>) evaluator.eval(Map.of());
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.6, within(1e-10));
        assertThat(mf.plausibility(Disease.COLD)).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void inlineConstruction_singleEnumKey() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("MassFunction.evidence([FLU: 0.8])")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> mf = (MassFunction<Disease>) evaluator.eval(Map.of());
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.8, within(1e-10));
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(0.2, within(1e-10));
    }


// --- End-to-end: inline construction + operators + queries ---

    @Test
    void inlineConstruction_sensorFusionWithTypedVariables() {
        Map<String, Type<?>> types = Map.of(
            "sensor1", Type.type(MassFunction.class),
            "sensor2", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
                            .<Object>out(Object.class)
                            .expression("sensor1 + sensor2")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> s1 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> s2 = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.4,
            EnumSet.of(Disease.COLD), 0.4));
        @SuppressWarnings("unchecked")
        MassFunction<Disease> combined = (MassFunction<Disease>) evaluator.eval(
            Map.of("sensor1", s1, "sensor2", s2));
        assertThat(combined.belief(Disease.FLU)).isGreaterThan(0.6);
        assertThat(combined.toHypothesis()).isEqualTo(Disease.FLU);
    }

    @Test
    void inlineConstruction_discountInline() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("MassFunction.evidence([FLU: 0.8]) ~discount 0.5")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .addOperator(ImperfectDiscount.class)
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> discounted = (MassFunction<Disease>) evaluator.eval(Map.of());
        assertThat(discounted.belief(Disease.FLU)).isCloseTo(0.4, within(1e-6));
    }

    @Test
    void inlineConstruction_remainderMass_assignedToFullFrame() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("MassFunction.evidence([FLU: 0.6, COLD|ALLERGY: 0.3])")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> mf = (MassFunction<Disease>) evaluator.eval(Map.of());
        assertThat(mf.mass(EnumSet.allOf(Disease.class))).isCloseTo(0.1, within(1e-10));
    }

    @Test
    void inlineConstruction_constructAndQueryBelief() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Double>out(Double.class)
                            .expression("MassFunction.evidence([FLU: 0.6, COLD: 0.3])#belief(Disease.FLU)")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        double result = evaluator.eval(Map.of());
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void inlineConstruction_compoundBeliefQuery() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Double>out(Double.class)
                            .expression("MassFunction.evidence([FLU: 0.6, COLD: 0.3]).belief(FLU|COLD)")
                            .imports(IMPORTS)
                            .staticImports(STATIC_IMPORTS)
                            .compile();

        double result = evaluator.eval(Map.of());
        assertThat(result).isCloseTo(0.9, within(1e-10));
    }

    @Test
    void inlineConstruction_evidenceWithMapLiteral_interpreted() {
        var evaluator = MVEL.<Object>map(Declaration.from(Map.of()))
                            .<Object>out(Object.class)
                            .expression("MassFunction.evidence([Disease.FLU: 0.6, Disease.COLD|Disease.ALLERGY: 0.3])")
                            .imports(INTERPRETED_IMPORTS)
                            .interpreted()
                            .compile();

        @SuppressWarnings("unchecked")
        MassFunction<Disease> mf = (MassFunction<Disease>) evaluator.eval(Map.of());
        assertThat(mf.belief(Disease.FLU)).isCloseTo(0.6, within(1e-10));
        assertThat(mf.plausibility(Disease.COLD)).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void hashTagBelief_interpreted() {
        Map<String, Type<?>> types = Map.of(
            "evidence", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("evidence#belief(Disease.FLU)")
            .imports(INTERPRETED_IMPORTS)
            .interpreted()
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("evidence", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }
}
