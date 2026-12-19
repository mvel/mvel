package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.transpiler.context.Declaration;
import org.mvel3.MVEL;
import org.mvel3.Type;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

public class MassFunctionHashTagTest {

    public enum Disease { FLU, COLD, ALLERGY }

    private static final Set<String> IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "org.mvel3.imperfect.MassFunctionHashTagTest.Disease",
        "java.util.EnumSet");
    private static final Set<String> INTERPRETED_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction",
        "org.mvel3.imperfect.MassFunctionHashTagTest.Disease",
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility",
        "java.util.EnumSet");
    private static final Set<String> STATIC_IMPORTS = Set.of(
        "org.mvel3.imperfect.MassFunction.belief",
        "org.mvel3.imperfect.MassFunction.plausibility",
        "org.mvel3.imperfect.MassFunctionHashTagTest.Disease.*");

    @Test
    void hashTag_belief_singleHypothesis_compiled() {
        Map<String, Type<?>> types = Map.of(
            "mf", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("mf#belief(Disease.FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("mf", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void hashTag_plausibility_singleHypothesis_compiled() {
        Map<String, Type<?>> types = Map.of(
            "mf", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("mf#plausibility(Disease.FLU)")
            .imports(IMPORTS)
            .staticImports(STATIC_IMPORTS)
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
        double result = evaluator.eval(Map.of("mf", mf));
        assertThat(result).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void hashTag_belief_singleHypothesis_interpreted() {
        Map<String, Type<?>> types = Map.of(
            "mf", Type.type(MassFunction.class));
        var evaluator = MVEL.<Object>map(Declaration.from(types))
            .<Double>out(Double.class)
            .expression("mf#belief(Disease.FLU)")
            .imports(INTERPRETED_IMPORTS)
            .interpreted()
            .compile();

        var mf = MassFunction.evidence(Map.of(
            EnumSet.of(Disease.FLU), 0.6,
            EnumSet.of(Disease.COLD), 0.3));
        double result = evaluator.eval(Map.of("mf", mf));
        assertThat(result).isCloseTo(0.6, within(1e-10));
    }
}
