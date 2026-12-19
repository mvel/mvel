package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.Probability;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Causal Reasoning in Bayesian Networks
 *
 * Theme: Public health epidemiology — investigating disease causes,
 * evaluating treatment effectiveness, and distinguishing correlation
 * from causation.
 *
 * Bayesian networks capture statistical associations, but observational
 * data conflates causal effects with confounding. CausalEngine implements
 * Pearl's do-calculus: do(X=x) "surgically" sets X while severing all
 * arrows into X, eliminating confounding bias.
 *
 * This tutorial progresses from "why observation misleads" through
 * interventions, counterfactuals, and multi-variable do-operations.
 */
class CausalReasoningTutorialTest {

    // ── Shared network ──────────────────────────────────────────────
    //
    //  A community health study tracks five variables:
    //
    //    Genetics ──→ Smoking ──→ LungCancer
    //       │                        ↑
    //       └────────────────────────┘
    //    AirPollution ──→ LungCancer
    //    LungCancer ──→ ChronicCough
    //
    //  Genetics confounds the Smoking→Cancer relationship: people with
    //  certain genetic markers are both more likely to smoke AND more
    //  susceptible to cancer independently.
    //
    //  AirPollution is an independent risk factor for cancer.
    //  ChronicCough is a downstream symptom of cancer.

    static BayesNetwork buildEpidemiologyNetwork() {
        return BayesNetworkBuilder.create("lung-cancer-study")
                .variable("Genetics", "low_risk", "high_risk")
                    .prior(0.7, 0.3)
                .variable("AirPollution", "low", "high")
                    .prior(0.6, 0.4)
                .variable("Smoking", "no", "yes")
                    .given("Genetics")
                    .cpt(0.85, 0.15,   // low_risk genetics: 15% smoke
                         0.40, 0.60)   // high_risk genetics: 60% smoke
                .variable("LungCancer", "no", "yes")
                    .given("Genetics", "Smoking", "AirPollution")
                    .cpt(
                         // Genetics=low_risk
                         0.99, 0.01,   // Smoking=no,  AirPollution=low
                         0.95, 0.05,   // Smoking=no,  AirPollution=high
                         0.90, 0.10,   // Smoking=yes, AirPollution=low
                         0.85, 0.15,   // Smoking=yes, AirPollution=high
                         // Genetics=high_risk
                         0.90, 0.10,   // Smoking=no,  AirPollution=low
                         0.80, 0.20,   // Smoking=no,  AirPollution=high
                         0.60, 0.40,   // Smoking=yes, AirPollution=low
                         0.45, 0.55)   // Smoking=yes, AirPollution=high
                .variable("ChronicCough", "no", "yes")
                    .given("LungCancer")
                    .cpt(0.95, 0.05,   // no cancer: 5% cough (baseline)
                         0.20, 0.80)   // cancer: 80% cough
                .build();
    }

    @Nested
    class Section1_ObservationVsIntervention {

        @Test
        void observing_smokers_overestimates_cancer_risk() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // Observational study: survey smokers and measure cancer rate.
            // This includes people who smoke BECAUSE of genetics that also
            // raise cancer risk — the association is inflated.
            BayesInstance<?> observed = new BayesInstance<>(
                    new JunctionTreeBuilder(network).build());
            observed.setHardEvidence("Smoking", "yes");
            observed.globalUpdate();
            Probability pCancerObserved = observed.posterior("LungCancer", 1);

            // Interventional: force people to smoke (do-calculus).
            // Severs Genetics→Smoking, isolating the TRUE causal effect.
            BayesInstance<?> intervened = CausalEngine.intervene(
                    network, "Smoking", "yes");
            Probability pCancerIntervened = intervened.posterior("LungCancer", 1);

            // Observation overestimates because it selects for high-risk genetics
            assertThat(pCancerObserved.value())
                    .isGreaterThan(pCancerIntervened.value());

            // The gap IS the confounding bias
            double confoundingBias = pCancerObserved.value() - pCancerIntervened.value();
            assertThat(confoundingBias).isGreaterThan(0.03);
        }

        @Test
        void intervention_isolates_true_smoking_effect() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // Compare do(Smoking=yes) vs do(Smoking=no)
            BayesInstance<?> doSmoke = CausalEngine.intervene(network, "Smoking", "yes");
            BayesInstance<?> doNotSmoke = CausalEngine.intervene(network, "Smoking", "no");

            double pCancerIfSmoke = doSmoke.posterior("LungCancer", 1).value();
            double pCancerIfNotSmoke = doNotSmoke.posterior("LungCancer", 1).value();

            // Smoking causally increases cancer risk
            assertThat(pCancerIfSmoke).isGreaterThan(pCancerIfNotSmoke);

            // The causal risk increase from smoking
            double causalRiskIncrease = pCancerIfSmoke - pCancerIfNotSmoke;
            assertThat(causalRiskIncrease).isGreaterThan(0.0).isLessThan(0.5);
        }

        @Test
        void air_pollution_has_no_confounder_so_observation_equals_intervention() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // AirPollution is a root node — no confounders to sever
            BayesInstance<?> observed = new BayesInstance<>(
                    new JunctionTreeBuilder(network).build());
            observed.setHardEvidence("AirPollution", "high");
            observed.globalUpdate();
            double pCancerObs = observed.posterior("LungCancer", 1).value();

            BayesInstance<?> intervened = CausalEngine.intervene(
                    network, "AirPollution", "high");
            double pCancerInt = intervened.posterior("LungCancer", 1).value();

            // Root nodes have no incoming edges to sever — do() = observe()
            assertThat(pCancerObs).isCloseTo(pCancerInt, within(1e-9));
        }
    }

    @Nested
    class Section2_CausalEffects {

        @Test
        void counterfactual_quantifies_confounding_bias() {
            BayesNetwork network = buildEpidemiologyNetwork();

            CounterfactualResult result = CausalEngine.counterfactual(
                    network, "Smoking", "yes", "LungCancer");

            // observational: P(Cancer=yes | see Smoking=yes) — biased
            // interventional: P(Cancer=yes | do(Smoking=yes)) — true causal
            assertThat(result.observational()[1])
                    .isGreaterThan(result.interventional()[1]);

            // causalEffect = interventional - observational (negative = confounding inflated)
            double effect = result.causalEffect(1);
            assertThat(effect).isNegative();

            // hasConfounding detects the gap
            assertThat(result.hasConfounding(0.01)).isTrue();
        }

        @Test
        void no_confounding_when_cause_is_direct() {
            // Simple Vaccination → Immunity network, no confounders
            BayesNetwork network = BayesNetworkBuilder.create("vaccine-trial")
                    .variable("Vaccination", "no", "yes")
                        .prior(0.5, 0.5)
                    .variable("Immunity", "none", "partial", "full")
                        .given("Vaccination")
                        .cpt(0.80, 0.15, 0.05,   // unvaccinated
                             0.05, 0.25, 0.70)    // vaccinated
                    .build();

            CounterfactualResult result = CausalEngine.counterfactual(
                    network, "Vaccination", "yes", "Immunity");

            // No confounders means observational = interventional
            assertThat(result.hasConfounding(0.001)).isFalse();
            for (int i = 0; i < result.observational().length; i++) {
                assertThat(result.observational()[i])
                        .isCloseTo(result.interventional()[i], within(1e-9));
            }
        }

        @Test
        void causal_effect_on_downstream_symptom() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // Does smoking CAUSE coughing? (via cancer)
            CounterfactualResult result = CausalEngine.counterfactual(
                    network, "Smoking", "yes", "ChronicCough");

            // Smoking → LungCancer → ChronicCough: indirect causal path
            double pCoughIntervened = result.interventional()[1];
            double pCoughObserved = result.observational()[1];

            // Both should show elevated cough risk vs baseline
            assertThat(pCoughIntervened).isGreaterThan(0.05);

            // Confounding inflates observed cough risk too
            assertThat(result.hasConfounding(0.01)).isTrue();
        }
    }

    @Nested
    class Section3_Counterfactuals {

        @Test
        void counterfactual_result_carries_full_distribution() {
            BayesNetwork network = buildEpidemiologyNetwork();

            CounterfactualResult result = CausalEngine.counterfactual(
                    network, "Smoking", "yes", "LungCancer");

            // Result includes both distributions, not just a scalar
            assertThat(result.targetOutcomes()).containsExactly("no", "yes");
            assertThat(result.observational()).hasSize(2);
            assertThat(result.interventional()).hasSize(2);

            // Both distributions are proper probabilities
            assertThat(result.observational()[0] + result.observational()[1])
                    .isCloseTo(1.0, within(0.001));
            assertThat(result.interventional()[0] + result.interventional()[1])
                    .isCloseTo(1.0, within(0.001));
        }

        @Test
        void counterfactual_metadata_identifies_the_query() {
            BayesNetwork network = buildEpidemiologyNetwork();

            CounterfactualResult result = CausalEngine.counterfactual(
                    network, "Smoking", "yes", "LungCancer");

            assertThat(result.interventionVar()).isEqualTo("Smoking");
            assertThat(result.state()).isEqualTo("yes");
            assertThat(result.targetVar()).isEqualTo("LungCancer");
        }

        @Test
        void comparing_interventions_on_different_risk_factors() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // Which matters more for cancer: eliminating smoking or pollution?
            BayesInstance<?> noSmoke = CausalEngine.intervene(network, "Smoking", "no");
            BayesInstance<?> lowPollution = CausalEngine.intervene(network, "AirPollution", "low");
            BayesInstance<?> baseline = new BayesInstance<>(
                    new JunctionTreeBuilder(network).build());
            baseline.globalUpdate();

            double baselineCancer = baseline.posterior("LungCancer", 1).value();
            double noSmokeCancer = noSmoke.posterior("LungCancer", 1).value();
            double lowPollCancer = lowPollution.posterior("LungCancer", 1).value();

            // Eliminating smoking has a clear causal effect
            assertThat(noSmokeCancer).isLessThan(baselineCancer);

            // AirPollution is a root node — do(low) is equivalent to observe(low).
            // The effect is small because the baseline already has 60% low pollution,
            // so forcing it to 100% low barely changes the marginal.
            assertThat(lowPollCancer).isCloseTo(baselineCancer, within(0.01));

            // Smoking elimination has a larger effect than pollution reduction
            assertThat(baselineCancer - noSmokeCancer)
                    .isGreaterThan(Math.abs(baselineCancer - lowPollCancer));
        }
    }

    @Nested
    class Section4_MultiVariableInterventions {

        @Test
        void simultaneous_intervention_on_smoking_and_pollution() {
            BayesNetwork network = buildEpidemiologyNetwork();

            BayesInstance<?> baseline = new BayesInstance<>(
                    new JunctionTreeBuilder(network).build());
            baseline.globalUpdate();
            double baselineCancer = baseline.posterior("LungCancer", 1).value();

            // Individual interventions
            BayesInstance<?> onlyNoSmoke = CausalEngine.intervene(network, "Smoking", "no");
            BayesInstance<?> onlyLowPoll = CausalEngine.intervene(network, "AirPollution", "low");
            double noSmokeCancer = onlyNoSmoke.posterior("LungCancer", 1).value();
            double lowPollCancer = onlyLowPoll.posterior("LungCancer", 1).value();

            // Combined: ban smoking AND reduce pollution
            BayesInstance<?> combined = CausalEngine.intervene(network,
                    Map.of("Smoking", "no", "AirPollution", "low"));
            double combinedCancer = combined.posterior("LungCancer", 1).value();

            // Combined is the best — lower than any single intervention
            assertThat(combinedCancer).isLessThan(noSmokeCancer + 1e-6);
            assertThat(combinedCancer).isLessThan(lowPollCancer);
            assertThat(combinedCancer).isLessThan(baselineCancer);

            // Ordering: combined ≤ noSmoke-only < lowPoll-only < baseline
            assertThat(noSmokeCancer).isLessThan(baselineCancer);
        }

        @Test
        void treatment_plus_dosage_intervention() {
            // Randomized clinical trial: Drug and Dosage are assigned
            // (root nodes), and both affect Recovery.
            // Drug also affects SideEffects. Dosage also affects SideEffects.
            BayesNetwork trial = BayesNetworkBuilder.create("clinical-trial")
                    .variable("Drug", "placebo", "active")
                        .prior(0.5, 0.5)
                    .variable("Dosage", "low", "high")
                        .prior(0.5, 0.5)
                    .variable("Recovery", "no", "yes")
                        .given("Drug", "Dosage")
                        .cpt(0.70, 0.30,   // placebo + low
                             0.60, 0.40,   // placebo + high
                             0.40, 0.60,   // active + low
                             0.15, 0.85)   // active + high
                    .variable("SideEffects", "none", "mild", "severe")
                        .given("Drug", "Dosage")
                        .cpt(0.80, 0.15, 0.05,   // placebo + low
                             0.70, 0.20, 0.10,   // placebo + high
                             0.50, 0.35, 0.15,   // active + low
                             0.30, 0.40, 0.30)   // active + high
                    .build();

            // do(Drug=active, Dosage=high): best recovery, worst side effects
            BayesInstance<?> fullTreatment = CausalEngine.intervene(trial,
                    Map.of("Drug", "active", "Dosage", "high"));

            Map<String, Probability> recoveryDist = fullTreatment.posteriors("Recovery");
            assertThat(recoveryDist.get("yes").value()).isCloseTo(0.85, within(0.01));

            Map<String, Probability> sideEffects = fullTreatment.posteriors("SideEffects");
            assertThat(sideEffects.get("severe").value()).isCloseTo(0.30, within(0.01));

            // do(Drug=active, Dosage=low): moderate recovery, fewer side effects
            BayesInstance<?> cautious = CausalEngine.intervene(trial,
                    Map.of("Drug", "active", "Dosage", "low"));

            assertThat(cautious.posteriors("Recovery").get("yes").value())
                    .isCloseTo(0.60, within(0.01));
            assertThat(cautious.posteriors("SideEffects").get("severe").value())
                    .isCloseTo(0.15, within(0.01));

            // Trade-off: higher dose improves recovery but worsens side effects
            assertThat(recoveryDist.get("yes").value())
                    .isGreaterThan(cautious.posteriors("Recovery").get("yes").value());
            assertThat(sideEffects.get("severe").value())
                    .isGreaterThan(cautious.posteriors("SideEffects").get("severe").value());
        }

        @Test
        void graph_surgery_preserves_original_network() {
            BayesNetwork network = buildEpidemiologyNetwork();

            // Verify the original network is not modified by interventions
            int nodeCountBefore = 0;
            for (var ignored : network) nodeCountBefore++;

            CausalEngine.intervene(network, Map.of("Smoking", "yes", "AirPollution", "high"));

            int nodeCountAfter = 0;
            for (var ignored : network) nodeCountAfter++;

            assertThat(nodeCountAfter).isEqualTo(nodeCountBefore);
        }
    }
}
