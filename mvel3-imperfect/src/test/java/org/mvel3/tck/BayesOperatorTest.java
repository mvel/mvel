package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.imperfect.Probability;
import org.mvel3.imperfect.ProbabilityBayes;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

public class BayesOperatorTest {

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final Map<String, Type<?>> TYPES = Map.of(
            "prior", Type.type(Probability.class));

    private Set<String> imports() {
        Set<String> imports = new HashSet<>();
        imports.add("org.mvel3.imperfect.Probability");
        imports.add("org.mvel3.imperfect.ProbabilityBayes");
        return imports;
    }

    @Test
    void bayesUpdate_singleLikelihoodRatio() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 10.0")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        Probability result = evaluator.eval(Map.of("prior", new Probability(0.01)));
        assertThat(result.value()).isCloseTo(0.0917, within(0.001));
    }

    @Test
    void bayesUpdate_chainedEvidence() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 10.0 bayes 5.0")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        Probability result = evaluator.eval(Map.of("prior", new Probability(0.01)));
        assertThat(result.value()).isCloseTo(0.336, within(0.01));
    }

    @Test
    void bayesUpdate_disconfirmatoryEvidence() {
        Evaluator<Map<String, Object>, Void, Probability> evaluator =
                MVEL.<Object>map(Declaration.from(TYPES))
                    .<Probability>out(Probability.class)
                    .expression("prior bayes 0.1")
                    .imports(imports())
                    .addOperator(ProbabilityBayes.class)
                    .compile();

        var prior = new Probability(0.5);
        Probability result = evaluator.eval(Map.of("prior", prior));
        assertThat(result.value()).isLessThan(prior.value());
    }
}
