package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Learning Bayesian Networks from Manufacturing Data
 *
 * Theme: a factory quality-control system. Temperature and pressure sensors
 * feed a production line; defect rates depend on these conditions. The
 * factory collects historical production data and uses it to learn the
 * relationships — first fitting parameters to a known structure, then
 * discovering the structure itself from raw observations.
 */
class NetworkLearningTutorialTest {

    // ── Section 1: Parameter Learning ───────────────────────────────────────
    //
    // When you know the causal structure (Temperature → Defect, Pressure → Defect)
    // but not the conditional probabilities, ParameterLearner estimates CPTs
    // from observed data using maximum likelihood with Laplace smoothing.

    @Nested
    class ParameterLearning {

        @Test
        void learnPriors_factoryShiftDistribution() {
            // The factory runs three shifts. We know the structure (just one
            // root node) and want to learn the shift distribution from logs.
            BayesNetwork structure = BayesNetworkBuilder.create()
                    .variable("Shift", "morning", "afternoon", "night")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                    .build();

            // 500 observations: morning=250, afternoon=150, night=100
            List<Map<String, String>> data = new ArrayList<>();
            for (int i = 0; i < 250; i++) data.add(Map.of("Shift", "morning"));
            for (int i = 0; i < 150; i++) data.add(Map.of("Shift", "afternoon"));
            for (int i = 0; i < 100; i++) data.add(Map.of("Shift", "night"));

            BayesNetwork learned = ParameterLearner.fit(structure, data);
            double[][] cpt = findVar(learned, "Shift").getProbabilityTable();

            // Laplace (alpha=1): (count+1)/(total+3)
            assertThat(cpt[0][0]).isCloseTo(251.0 / 503, within(0.01));  // morning
            assertThat(cpt[0][1]).isCloseTo(151.0 / 503, within(0.01));  // afternoon
            assertThat(cpt[0][2]).isCloseTo(101.0 / 503, within(0.01));  // night
        }

        @Test
        void learnConditionalProbabilities_temperatureAffectsDefects() {
            // Structure: Temperature → Defect
            // High temperature causes more defects.
            BayesNetwork structure = BayesNetworkBuilder.create()
                    .variable("Temperature", "normal", "high").prior(0.5, 0.5)
                    .variable("Defect", "yes", "no")
                        .given("Temperature").cpt(0.5, 0.5, 0.5, 0.5)
                    .build();

            List<Map<String, String>> data = generateTempDefectData(1000, 42L);

            BayesNetwork learned = ParameterLearner.fit(structure, data);
            double[][] defectCpt = findVar(learned, "Defect").getProbabilityTable();

            // When temperature is normal: low defect rate (~10%)
            assertThat(defectCpt[0][0]).isCloseTo(0.1, within(0.05));
            // When temperature is high: high defect rate (~60%)
            assertThat(defectCpt[1][0]).isCloseTo(0.6, within(0.05));
        }

        @Test
        void laplaceSmoothingPreventsZeroProbabilities() {
            // With very few observations, unsmoothed MLE can produce P=0
            // for unobserved combinations. Laplace smoothing with alpha > 0
            // ensures every outcome has a non-zero probability.
            BayesNetwork structure = BayesNetworkBuilder.create()
                    .variable("Material", "steel", "aluminum").prior(0.5, 0.5)
                    .variable("Defect", "yes", "no")
                        .given("Material").cpt(0.5, 0.5, 0.5, 0.5)
                    .build();

            // Only 4 observations — aluminum+defect never observed
            List<Map<String, String>> data = List.of(
                    Map.of("Material", "steel", "Defect", "yes"),
                    Map.of("Material", "steel", "Defect", "no"),
                    Map.of("Material", "aluminum", "Defect", "no"),
                    Map.of("Material", "aluminum", "Defect", "no"));

            // High alpha (10) spreads probability more uniformly
            BayesNetwork smoothed = ParameterLearner.fit(structure, data, 10.0);
            double[][] cpt = findVar(smoothed, "Defect").getProbabilityTable();

            // aluminum+defect=yes was never observed, but smoothing ensures P > 0
            assertThat(cpt[1][0]).isGreaterThan(0.0);
            // Both columns should still sum to 1.0
            assertThat(cpt[0][0] + cpt[0][1]).isCloseTo(1.0, within(0.001));
            assertThat(cpt[1][0] + cpt[1][1]).isCloseTo(1.0, within(0.001));
        }
    }

    // ── Section 2: Structure Learning ───────────────────────────────────────
    //
    // When you don't know the causal structure, structure learning algorithms
    // discover it from data. The PC algorithm uses conditional independence
    // tests; hill climbing searches over graph structures to maximize a score.

    @Nested
    class StructureLearning {

        @Test
        void pcAlgorithm_discoversTwoVariableDependency() {
            // Generate data where Temperature → Defect.
            // PC algorithm should discover this edge.
            List<Map<String, String>> data = generateTempDefectData(500, 42L);

            StructureResult result = StructureLearner.pc(data, 0.05);

            assertThat(result.algorithm()).isEqualTo("PC");
            assertThat(result.networkSpec().edges()).isNotEmpty();

            Set<String> connectedVars = result.networkSpec().edges().stream()
                    .flatMap(e -> java.util.stream.Stream.of(e.from(), e.to()))
                    .collect(Collectors.toSet());
            assertThat(connectedVars).contains("Temperature", "Defect");
        }

        @Test
        void hillClimbing_discoversTwoVariableDependency() {
            List<Map<String, String>> data = generateTempDefectData(500, 42L);

            StructureResult result = StructureLearner.hillClimbing(data);

            assertThat(result.algorithm()).isEqualTo("HillClimbing");
            assertThat(result.networkSpec().edges()).isNotEmpty();
        }

        @Test
        void threeVariableChain_discoversBothEdges() {
            // Temperature → Pressure → Defect
            List<Map<String, String>> data = generateThreeVarChain(1000, 42L);

            StructureResult result = StructureLearner.pc(data, 0.05);

            assertThat(result.networkSpec().edges()).hasSize(2);
            assertThat(result.networkSpec().variables()).hasSize(3);
        }

        @Test
        void diagnostics_revealAlgorithmInternals() {
            List<Map<String, String>> data = generateTempDefectData(500, 42L);

            StructureResult pcResult = StructureLearner.pc(data, 0.05);
            assertThat(pcResult.diagnostics())
                    .isInstanceOf(StructureDiagnostics.PcDiagnostics.class);
            var pcDiag = (StructureDiagnostics.PcDiagnostics) pcResult.diagnostics();
            assertThat(pcDiag.totalTests()).isGreaterThan(0);

            StructureResult hcResult = StructureLearner.hillClimbing(data,
                    StructuralConstraints.none(), 3, 42L);
            assertThat(hcResult.diagnostics())
                    .isInstanceOf(StructureDiagnostics.HillClimbingDiagnostics.class);
            var hcDiag = (StructureDiagnostics.HillClimbingDiagnostics) hcResult.diagnostics();
            assertThat(hcDiag.totalOperations()).isGreaterThan(0);
        }
    }

    // ── Section 3: Combined Pipeline ────────────────────────────────────────
    //
    // The full workflow: discover structure → fit parameters → run inference.

    @Nested
    class CombinedPipeline {

        @Test
        void discoverThenFit_producesWorkingModel() {
            // Step 1: collect production data
            List<Map<String, String>> data = generateTempDefectData(500, 42L);

            // Step 2: discover structure
            StructureResult structure = StructureLearner.hillClimbing(data);

            // Step 3: fit parameters
            BayesNetwork learned = structure.toBayesNetwork(data);

            // Step 4: use the model for inference
            JunctionTree tree = new JunctionTreeBuilder(learned).build();
            BayesInstance<?> instance = new BayesInstance<>(tree);

            instance.setHardEvidence("Temperature", "high");
            instance.globalUpdate();
            double[] defectDist = instance.marginalize("Defect").getDistribution();

            // High temperature should produce elevated defect probability
            assertThat(defectDist[0]).isGreaterThan(0.3);
        }

        @Test
        void logLikelihood_evaluatesModelFit() {
            // Log-likelihood measures how well a model explains the data.
            // A model learned from the data should fit better than a random one.
            List<Map<String, String>> data = generateTempDefectData(500, 42L);

            StructureResult structure = StructureLearner.hillClimbing(data);
            BayesNetwork learned = structure.toBayesNetwork(data);

            BayesNetwork naive = BayesNetworkBuilder.create()
                    .variable("Temperature", "normal", "high").prior(0.5, 0.5)
                    .variable("Defect", "yes", "no").prior(0.5, 0.5)
                    .build();

            double learnedLL = ModelValidator.logLikelihood(learned, data);
            double naiveLL = ModelValidator.logLikelihood(naive, data);

            assertThat(learnedLL).isNegative();
            assertThat(naiveLL).isNegative();
            assertThat(learnedLL).isGreaterThan(naiveLL);
        }
    }

    // ── Data generators ─────────────────────────────────────────────────────

    private static List<Map<String, String>> generateTempDefectData(int n, long seed) {
        var rng = new Random(seed);
        var data = new ArrayList<Map<String, String>>();
        for (int i = 0; i < n; i++) {
            String temp = rng.nextDouble() < 0.7 ? "normal" : "high";
            double defectProb = temp.equals("normal") ? 0.1 : 0.6;
            String defect = rng.nextDouble() < defectProb ? "yes" : "no";
            data.add(Map.of("Temperature", temp, "Defect", defect));
        }
        return data;
    }

    private static List<Map<String, String>> generateThreeVarChain(int n, long seed) {
        var rng = new Random(seed);
        var data = new ArrayList<Map<String, String>>();
        for (int i = 0; i < n; i++) {
            String temp = rng.nextDouble() < 0.6 ? "normal" : "high";
            double pressProb = temp.equals("normal") ? 0.8 : 0.3;
            String pressure = rng.nextDouble() < pressProb ? "normal" : "high";
            double defProb = pressure.equals("normal") ? 0.05 : 0.5;
            String defect = rng.nextDouble() < defProb ? "yes" : "no";
            data.add(Map.of("Temperature", temp, "Pressure", pressure, "Defect", defect));
        }
        return data;
    }

    private static BayesVariable<?> findVar(BayesNetwork network, String name) {
        for (var node : network) {
            if (node.getContent().getName().equals(name)) {
                return node.getContent();
            }
        }
        throw new IllegalArgumentException("Variable not found: " + name);
    }
}
