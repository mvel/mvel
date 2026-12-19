package org.mvel3.tck;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Type;
import org.mvel3.imperfect.MassFunction;
import org.mvel3.imperfect.Probability;
import org.mvel3.imperfect.bayes.BayesInstance;
import org.mvel3.imperfect.bayes.BayesNetworkBuilder;
import org.mvel3.imperfect.bayes.BayesNetwork;
import org.mvel3.imperfect.bayes.CausalEngine;
import org.mvel3.imperfect.bayes.JunctionTreeBuilder;
import org.mvel3.imperfect.bayes.naive.FeatureLikelihood;
import org.mvel3.imperfect.bayes.naive.NaiveBayesClassifier;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * TCK: Bayesian Inference Engine Integration with MVEL Expressions
 *
 * Theme: a hospital diagnostic system where MVEL expressions orchestrate
 * Bayesian networks, Naive Bayes classifiers, and Dempster-Shafer
 * sensor fusion. Each test verifies that the inference APIs work
 * correctly when invoked from MVEL expressions in both compiled and
 * interpreted modes.
 *
 * These tests complement the pure-Java tutorial tests by verifying the
 * expression-language integration: type resolution, method dispatch,
 * and operator interplay with Probability values.
 */
public class BayesInferenceIntegrationTest implements DualModeTest {

    @Override
    public Set<String> getImports() {
        Set<String> imports = DualModeTest.super.getImports();
        imports.add("org.mvel3.imperfect.Probability");
        imports.add("org.mvel3.imperfect.MassFunction");
        imports.add("org.mvel3.imperfect.bayes.BayesInstance");
        imports.add("org.mvel3.imperfect.bayes.BayesNetworkBuilder");
        imports.add("org.mvel3.imperfect.bayes.CausalEngine");
        imports.add("org.mvel3.imperfect.bayes.naive.NaiveBayesClassifier");
        imports.add("org.mvel3.imperfect.bayes.naive.FeatureLikelihood");
        return imports;
    }

    // ── Section 1: Junction Tree Posterior Queries ──────────────────

    @Nested
    class JunctionTreePosteriors {

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static final Map<String, Type<?>> MODEL_TYPES = Map.of(
                "model", Type.type(BayesInstance.class));

        private BayesInstance<?> pneumoniaModel() {
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Disease", "pneumonia", "healthy")
                                .prior(0.05, 0.95)
                            .variable("Cough", "present", "absent")
                                .given("Disease")
                                .cpt(0.90, 0.10,
                                     0.10, 0.90)
                            .buildJunctionTree());
            model.globalUpdate();
            return model;
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void queryPosterior_returnsProbability(ExecutionMode mode) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("model", pneumoniaModel());

            Probability result = (Probability) eval(mode,
                    "model.posterior(\"Disease\", 0)",
                    MODEL_TYPES, vars);

            assertThat(result.value())
                    .as("Prior P(pneumonia) before evidence")
                    .isCloseTo(0.05, within(0.001));
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void setEvidenceAndUpdate_shiftsPosterior(ExecutionMode mode) {
            BayesInstance<?> model = pneumoniaModel();
            model.setEvidence("Cough", "present");
            model.globalUpdate();

            Map<String, Object> vars = new HashMap<>();
            vars.put("model", model);

            Probability result = (Probability) eval(mode,
                    "model.posterior(\"Disease\", 0)",
                    MODEL_TYPES, vars);

            assertThat(result.value())
                    .as("P(pneumonia | cough present) should increase from prior 5%")
                    .isGreaterThan(0.05);
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void queryHypothesis_returnsMostLikely(ExecutionMode mode) {
            BayesInstance<?> model = pneumoniaModel();
            model.setEvidence("Cough", "present");
            model.globalUpdate();

            Map<String, Object> vars = new HashMap<>();
            vars.put("model", model);

            String result = (String) eval(mode,
                    "model.hypothesis(\"Disease\")",
                    MODEL_TYPES, vars);

            assertThat(result).isIn("pneumonia", "healthy");
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void posteriorsMap_allOutcomes(ExecutionMode mode) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("model", pneumoniaModel());

            @SuppressWarnings("unchecked")
            Map<String, Probability> result = (Map<String, Probability>) eval(mode,
                    "model.posteriors(\"Disease\")",
                    MODEL_TYPES, vars);

            assertThat(result).containsKeys("pneumonia", "healthy");
            double sum = result.values().stream()
                    .mapToDouble(Probability::value).sum();
            assertThat(sum).isCloseTo(1.0, within(0.001));
        }
    }

    // ── Section 2: Naive Bayes Classification ──────────────────────

    @Nested
    class NaiveBayesClassification {

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static final Map<String, Type<?>> NB_TYPES = Map.of(
                "classifier", Type.type(NaiveBayesClassifier.class));

        private NaiveBayesClassifier triageClassifier() {
            return NaiveBayesClassifier.builder()
                    .outcomes("emergency", "urgent", "routine")
                    .priors(0.1, 0.3, 0.6)
                    .feature("painLevel",
                            new FeatureLikelihood(
                                    List.of("severe", "moderate", "mild"),
                                    new double[][]{{0.70, 0.20, 0.10},
                                                   {0.20, 0.50, 0.30},
                                                   {0.05, 0.25, 0.70}}))
                    .feature("vitalSigns",
                            new FeatureLikelihood(
                                    List.of("abnormal", "borderline", "normal"),
                                    new double[][]{{0.80, 0.15, 0.05},
                                                   {0.20, 0.40, 0.40},
                                                   {0.05, 0.15, 0.80}}))
                    .build();
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void classifyWinner_emergencyCase(ExecutionMode mode) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("classifier", triageClassifier());

            String result = (String) eval(mode,
                    "classifier.classifyWinner(Map.of(" +
                    "\"painLevel\", \"severe\", " +
                    "\"vitalSigns\", \"abnormal\"))",
                    NB_TYPES, vars);

            assertThat(result).isEqualTo("emergency");
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void classifyPosteriors_sumToOne(ExecutionMode mode) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("classifier", triageClassifier());

            @SuppressWarnings("unchecked")
            Map<String, Probability> result = (Map<String, Probability>) eval(mode,
                    "classifier.classify(Map.of(" +
                    "\"painLevel\", \"moderate\", " +
                    "\"vitalSigns\", \"borderline\"))",
                    NB_TYPES, vars);

            double sum = result.values().stream()
                    .mapToDouble(Probability::value).sum();
            assertThat(sum).isCloseTo(1.0, within(1e-9));
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void classifyRoutineCase(ExecutionMode mode) {
            Map<String, Object> vars = new HashMap<>();
            vars.put("classifier", triageClassifier());

            @SuppressWarnings("unchecked")
            Map<String, Probability> result = (Map<String, Probability>) eval(mode,
                    "classifier.classify(Map.of(" +
                    "\"painLevel\", \"mild\", " +
                    "\"vitalSigns\", \"normal\"))",
                    NB_TYPES, vars);

            assertThat(result.get("routine").value())
                    .as("Mild pain + normal vitals → routine")
                    .isGreaterThan(result.get("emergency").value());
        }
    }

    // ── Section 3: Causal Intervention ─────────────────────────────

    @Nested
    class CausalIntervention {

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static final Map<String, Type<?>> CAUSAL_TYPES = Map.of(
                "pCancerObs", Type.type(Probability.class),
                "pCancerInt", Type.type(Probability.class));

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void interventionDiffersFromObservation(ExecutionMode mode) {
            // Epidemiology network: Genetics confounds Smoking→Cancer.
            // Observation overestimates the causal effect of smoking.
            BayesNetwork network = BayesNetworkBuilder.create()
                    .variable("Genetics", "low_risk", "high_risk")
                        .prior(0.7, 0.3)
                    .variable("Smoking", "no", "yes")
                        .given("Genetics")
                        .cpt(0.85, 0.15,
                             0.40, 0.60)
                    .variable("Cancer", "no", "yes")
                        .given("Genetics", "Smoking")
                        .cpt(0.99, 0.01,   // low_risk, no
                             0.90, 0.10,   // low_risk, yes
                             0.90, 0.10,   // high_risk, no
                             0.60, 0.40)   // high_risk, yes
                    .build();

            // Observational: P(Cancer=yes | Smoking=yes)
            BayesInstance<?> observed = new BayesInstance<>(
                    new JunctionTreeBuilder(network).build());
            observed.setHardEvidence("Smoking", "yes");
            observed.globalUpdate();
            Probability pCancerObs = observed.posterior("Cancer", 1);

            // Interventional: do(Smoking=yes) severs Genetics→Smoking
            BayesInstance<?> intervened = CausalEngine.intervene(
                    network, "Smoking", "yes");
            Probability pCancerInt = intervened.posterior("Cancer", 1);

            Map<String, Object> vars = new HashMap<>();
            vars.put("pCancerObs", pCancerObs);
            vars.put("pCancerInt", pCancerInt);

            // Observation overestimates because it selects for high-risk genetics
            Boolean result = (Boolean) eval(mode,
                    "pCancerObs.value() > pCancerInt.value()",
                    CAUSAL_TYPES, vars);

            assertThat(result)
                    .as("Observational P(Cancer|Smoking) > interventional P(Cancer|do(Smoking))")
                    .isTrue();
        }
    }

    // ── Section 4: MassFunction Bridge in Expressions ──────────────

    @Nested
    class MassFunctionBridge {

        enum Diagnosis { FLU, COLD }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static final Map<String, Type<?>> BRIDGE_TYPES = Map.of(
                "model", Type.type(BayesInstance.class),
                "sensorProb", Type.type(Probability.class));

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void pignisticProbabilityInExpression(ExecutionMode mode) {
            // Convert DS evidence to pignistic, feed to BJT, query posterior
            MassFunction<Diagnosis> sensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Diagnosis.FLU), 0.7,
                    EnumSet.of(Diagnosis.COLD), 0.1));

            double[] betP = sensor.toPignisticDistribution(Diagnosis.values());

            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "flu", "cold")
                                .prior(0.5, 0.5)
                            .buildJunctionTree());
            model.setEvidence("Diagnosis", betP);
            model.globalUpdate();

            Probability fluProb = model.posterior("Diagnosis", 0);

            Map<String, Object> vars = new HashMap<>();
            vars.put("sensorProb", fluProb);

            Probability result = (Probability) eval(mode,
                    "sensorProb",
                    BRIDGE_TYPES, vars);

            assertThat(result.value())
                    .as("FLU posterior after DS evidence bridge")
                    .isGreaterThan(0.5);
        }

        @ParameterizedTest
        @EnumSource(ExecutionMode.class)
        void posteriorComparisonInExpression(ExecutionMode mode) {
            // Compare two posteriors using Probability operators in MVEL
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Disease", "flu", "cold")
                                .prior(0.3, 0.7)
                            .variable("Fever", "high", "normal")
                                .given("Disease")
                                .cpt(0.80, 0.20,
                                     0.20, 0.80)
                            .buildJunctionTree());
            model.setEvidence("Fever", "high");
            model.globalUpdate();

            Probability fluProb = model.posterior("Disease", 0);
            Probability coldProb = model.posterior("Disease", 1);

            Map<String, Object> vars = new HashMap<>();
            vars.put("fluProb", fluProb);
            vars.put("coldProb", coldProb);

            @SuppressWarnings({"unchecked", "rawtypes"})
            Map<String, Type<?>> types = Map.of(
                    "fluProb", Type.type(Probability.class),
                    "coldProb", Type.type(Probability.class));

            Boolean result = (Boolean) eval(mode,
                    "fluProb.value() > coldProb.value()",
                    types, vars);

            assertThat(result)
                    .as("Flu should be more likely than cold given high fever with these priors")
                    .isTrue();
        }
    }
}
