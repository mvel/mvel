package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.Probability;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Bayesian Inference for Medical Diagnosis
 *
 * Theme: a hospital emergency department triaging patients. Each test
 * is a scenario the triage system would encounter — from building a
 * diagnostic model to updating beliefs as lab results arrive.
 *
 * Sections build progressively: constructing networks, querying
 * posteriors, incorporating evidence, iterative updating, and
 * inspecting engine statistics.
 */
class BayesInferenceTutorialTest {

    // ── Section 1: Building Networks ─────────────────────────────

    @Nested
    class BuildingNetworks {

        @Test
        void simpleNetwork_diseaseToSymptom() {
            // A patient either has pneumonia or is healthy.
            // Pneumonia causes coughing 90% of the time; healthy patients cough 10%.
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Condition", "pneumonia", "healthy")
                                .prior(0.05, 0.95)
                            .variable("Cough", "present", "absent")
                                .given("Condition")
                                .cpt(0.90, 0.10,   // P(Cough | pneumonia)
                                     0.10, 0.90)   // P(Cough | healthy)
                            .buildJunctionTree());

            model.globalUpdate();

            // Before any observation, the prior prevalence holds.
            assertThat(model.posterior("Condition", 0).value())
                    .as("Prior P(pneumonia) = 5%")
                    .isCloseTo(0.05, within(0.001));
        }

        @Test
        void multiParentNetwork_twoDiseasesShareSymptoms() {
            // Flu and strep throat both cause fever, but with different
            // probabilities. The network captures this overlap.
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Flu", "yes", "no").prior(0.15, 0.85)
                            .variable("Strep", "yes", "no").prior(0.10, 0.90)
                            .variable("Fever", "high", "normal")
                                .given("Flu", "Strep")
                                .cpt(0.95, 0.05,   // both present
                                     0.80, 0.20,   // flu only
                                     0.70, 0.30,   // strep only
                                     0.05, 0.95)   // neither
                            .buildJunctionTree());

            model.globalUpdate();

            // Fever probability reflects the combined prevalence of both diseases.
            Probability pFever = model.posterior("Fever", 0);
            assertThat(pFever.value())
                    .as("Prior P(Fever=high) is a weighted mix of all parent combinations")
                    .isBetween(0.10, 0.30);
        }

        @Test
        void threeLevelNetwork_diseaseThroughMechanismToObservation() {
            // Disease → Inflammation → Swelling: a causal chain.
            // Each level depends only on its immediate parent.
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Infection", "bacterial", "viral", "none")
                                .prior(0.10, 0.30, 0.60)
                            .variable("Inflammation", "severe", "mild", "none")
                                .given("Infection")
                                .cpt(0.70, 0.25, 0.05,  // bacterial
                                     0.20, 0.50, 0.30,  // viral
                                     0.02, 0.08, 0.90)  // none
                            .variable("Swelling", "visible", "hidden")
                                .given("Inflammation")
                                .cpt(0.90, 0.10,  // severe
                                     0.40, 0.60,  // mild
                                     0.05, 0.95)  // none
                            .buildJunctionTree());

            model.globalUpdate();

            Map<String, Probability> swelling = model.posteriors("Swelling");
            assertThat(swelling).hasSize(2);
            assertThat(swelling.get("visible").value() + swelling.get("hidden").value())
                    .isCloseTo(1.0, within(0.001));
        }
    }

    // ── Section 2: Querying Posteriors ────────────────────────────

    @Nested
    class QueryingPosteriors {

        private final BayesInstance<?> triageModel = buildTriageModel();

        @Test
        void posterior_returnsProbabilityForSpecificState() {
            triageModel.globalUpdate();

            // Index 0 = "appendicitis", index 1 = "gastritis", index 2 = "healthy"
            Probability pAppendicitis = triageModel.posterior("Diagnosis", 0);
            assertThat(pAppendicitis.value())
                    .as("Prior prevalence of appendicitis in ED population")
                    .isCloseTo(0.05, within(0.001));
        }

        @Test
        void posteriors_returnsNamedMapForAllStates() {
            triageModel.globalUpdate();

            Map<String, Probability> diagnosis = triageModel.posteriors("Diagnosis");
            assertThat(diagnosis).containsKeys("appendicitis", "gastritis", "healthy");
            assertThat(diagnosis.get("appendicitis").value()).isCloseTo(0.05, within(0.001));
            assertThat(diagnosis.get("gastritis").value()).isCloseTo(0.15, within(0.001));
            assertThat(diagnosis.get("healthy").value()).isCloseTo(0.80, within(0.001));
        }

        @Test
        void posteriors_alwaysSumToOne() {
            triageModel.globalUpdate();

            double sum = triageModel.posteriors("Diagnosis").values().stream()
                    .mapToDouble(Probability::value).sum();
            assertThat(sum).isCloseTo(1.0, within(0.001));
        }

        @Test
        void hypothesis_returnsHighestPosteriorState() {
            triageModel.globalUpdate();

            // With these priors, most patients are healthy.
            String best = triageModel.hypothesis("Diagnosis");
            assertThat(best).isEqualTo("healthy");
        }

        private BayesInstance<?> buildTriageModel() {
            return new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "appendicitis", "gastritis", "healthy")
                                .prior(0.05, 0.15, 0.80)
                            .variable("AbdominalPain", "severe", "mild", "none")
                                .given("Diagnosis")
                                .cpt(0.80, 0.15, 0.05,  // appendicitis
                                     0.30, 0.50, 0.20,  // gastritis
                                     0.02, 0.08, 0.90)  // healthy
                            .buildJunctionTree());
        }
    }

    // ── Section 3: Setting Evidence ──────────────────────────────

    @Nested
    class SettingEvidence {

        @Test
        void hardEvidence_observedSymptomShiftsPosterior() {
            // Patient presents with severe abdominal pain.
            BayesInstance<?> model = buildDiagnosticModel();

            model.setHardEvidence("AbdominalPain", "severe");
            model.globalUpdate();

            // Severe pain makes appendicitis much more likely.
            Probability pAppend = model.posterior("Diagnosis", 0);
            assertThat(pAppend.value())
                    .as("P(appendicitis | severe pain) should rise from 5% prior")
                    .isGreaterThan(0.15);
        }

        @Test
        void softEvidence_uncertainObservationPartiallyShiftsPosterior() {
            // The nurse isn't sure about pain severity: 70% likely severe, 30% mild.
            BayesInstance<?> model = buildDiagnosticModel();

            model.setLikelihood("AbdominalPain", new double[]{0.70, 0.25, 0.05});
            model.globalUpdate();

            Probability pAppend = model.posterior("Diagnosis", 0);
            assertThat(pAppend.value())
                    .as("Soft evidence shifts less than hard evidence")
                    .isGreaterThan(0.05);
        }

        @Test
        void multipleEvidence_combiningObservationsNarrowsDiagnosis() {
            BayesInstance<?> model = buildFullDiagnosticModel();

            // Patient has severe pain AND high fever — classic appendicitis.
            model.setHardEvidence("AbdominalPain", "severe");
            model.setHardEvidence("Fever", "high");
            model.globalUpdate();

            String diagnosis = model.hypothesis("Diagnosis");
            assertThat(diagnosis)
                    .as("Severe pain + high fever → appendicitis most likely")
                    .isEqualTo("appendicitis");
        }

        @Test
        void evidenceOnChildRevisesParent_diagnosticReasoning() {
            // Classic diagnostic reasoning: observing a symptom (child)
            // revises our belief about the disease (parent).
            BayesInstance<?> model = buildFullDiagnosticModel();

            double priorAppend = model.posterior("Diagnosis", 0).value();
            model.setHardEvidence("Fever", "high");
            model.globalUpdate();
            double posteriorAppend = model.posterior("Diagnosis", 0).value();

            assertThat(posteriorAppend)
                    .as("Observing fever raises appendicitis probability")
                    .isGreaterThan(priorAppend);
        }

        private BayesInstance<?> buildDiagnosticModel() {
            return new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "appendicitis", "gastritis", "healthy")
                                .prior(0.05, 0.15, 0.80)
                            .variable("AbdominalPain", "severe", "mild", "none")
                                .given("Diagnosis")
                                .cpt(0.80, 0.15, 0.05,
                                     0.30, 0.50, 0.20,
                                     0.02, 0.08, 0.90)
                            .buildJunctionTree());
        }

        private BayesInstance<?> buildFullDiagnosticModel() {
            return new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "appendicitis", "gastritis", "healthy")
                                .prior(0.05, 0.15, 0.80)
                            .variable("AbdominalPain", "severe", "mild", "none")
                                .given("Diagnosis")
                                .cpt(0.80, 0.15, 0.05,
                                     0.30, 0.50, 0.20,
                                     0.02, 0.08, 0.90)
                            .variable("Fever", "high", "normal")
                                .given("Diagnosis")
                                .cpt(0.70, 0.30,   // appendicitis
                                     0.40, 0.60,   // gastritis
                                     0.05, 0.95)   // healthy
                            .buildJunctionTree());
        }
    }

    // ── Section 4: Iterative Updating ────────────────────────────

    @Nested
    class IterativeUpdating {

        @Test
        void progressiveEvidence_posteriorConvergesWithMoreData() {
            // A patient arrives. Each new observation narrows the diagnosis.
            BayesInstance<?> model = buildERModel();
            model.globalUpdate();

            // Step 1: prior — healthy is most likely.
            double afterPrior = model.posterior("Diagnosis", 0).value();
            assertThat(model.hypothesis("Diagnosis")).isEqualTo("healthy");

            // Step 2: patient reports severe pain.
            model.setHardEvidence("AbdominalPain", "severe");
            model.globalUpdate();
            double afterPain = model.posterior("Diagnosis", 0).value();
            assertThat(afterPain).as("Pain evidence raises appendicitis probability")
                    .isGreaterThan(afterPrior);

            // Step 3: lab shows elevated white blood cell count.
            model.setHardEvidence("WBC", "elevated");
            model.globalUpdate();
            double afterLab = model.posterior("Diagnosis", 0).value();
            assertThat(afterLab).as("Lab evidence further raises appendicitis probability")
                    .isGreaterThan(afterPain);

            // The diagnosis converges toward appendicitis.
            assertThat(model.hypothesis("Diagnosis")).isEqualTo("appendicitis");
        }

        @Test
        void evidenceRetraction_correctedObservationRevisesBeliefs() {
            BayesInstance<?> model = buildERModel();

            // Nurse initially reports high fever.
            model.setHardEvidence("Fever", "high");
            model.globalUpdate();
            double withFever = model.posterior("Diagnosis", 0).value();

            // Thermometer was miscalibrated — retract and re-enter normal.
            model.unsetLikelihood("Fever");
            model.setHardEvidence("Fever", "normal");
            model.globalUpdate();
            double corrected = model.posterior("Diagnosis", 0).value();

            assertThat(corrected)
                    .as("Correcting fever from high to normal lowers appendicitis probability")
                    .isLessThan(withFever);
        }

        @Test
        void batchEvidence_simultaneousObservationsMatchSequential() {
            BayesInstance<?> sequential = buildERModel();
            sequential.setHardEvidence("AbdominalPain", "severe");
            sequential.globalUpdate();
            sequential.setHardEvidence("Fever", "high");
            sequential.globalUpdate();
            double seqResult = sequential.posterior("Diagnosis", 0).value();

            BayesInstance<?> batch = buildERModel();
            batch.batchSetEvidence(Map.of(
                    "AbdominalPain", new double[]{1.0, 0.0, 0.0},
                    "Fever", new double[]{1.0, 0.0, 0.0}));
            batch.globalUpdate();
            double batchResult = batch.posterior("Diagnosis", 0).value();

            assertThat(batchResult)
                    .as("Batch evidence produces the same posterior as sequential evidence")
                    .isCloseTo(seqResult, within(0.001));
        }

        private BayesInstance<?> buildERModel() {
            return new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "appendicitis", "gastritis", "healthy")
                                .prior(0.05, 0.15, 0.80)
                            .variable("AbdominalPain", "severe", "mild", "none")
                                .given("Diagnosis")
                                .cpt(0.80, 0.15, 0.05,
                                     0.30, 0.50, 0.20,
                                     0.02, 0.08, 0.90)
                            .variable("Fever", "high", "low", "normal")
                                .given("Diagnosis")
                                .cpt(0.70, 0.20, 0.10,
                                     0.40, 0.30, 0.30,
                                     0.05, 0.10, 0.85)
                            .variable("WBC", "elevated", "normal")
                                .given("Diagnosis")
                                .cpt(0.85, 0.15,   // appendicitis
                                     0.30, 0.70,   // gastritis
                                     0.10, 0.90)   // healthy
                            .buildJunctionTree());
        }
    }

    // ── Section 5: Network Statistics ─────────────────────────────

    @Nested
    class NetworkStatistics {

        @Test
        void stats_reportNetworkStructureAndPropagation() {
            BayesInstance<?> model = buildMonitoredModel();
            model.setHardEvidence("Symptom", "present");
            model.globalUpdate();

            BayesStats stats = model.getStats();
            assertThat(stats.totalCliqueCount())
                    .as("Junction tree has at least one clique")
                    .isGreaterThanOrEqualTo(1);
            assertThat(stats.lastPropagationNanos())
                    .as("Propagation time is recorded")
                    .isGreaterThan(0);
            assertThat(stats.evidenceVariableCount())
                    .as("One variable has evidence set")
                    .isEqualTo(1);
        }

        @Test
        void sensitivity_measuresEvidenceImpactOnTarget() {
            // Sensitivity requires evidence to be set, then measures how
            // much removing it changes the target posterior (KL divergence).
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Disease", "present", "absent")
                                .prior(0.10, 0.90)
                            .variable("Biomarker", "positive", "negative")
                                .given("Disease")
                                .cpt(0.95, 0.05,
                                     0.10, 0.90)
                            .variable("Symptom", "severe", "mild")
                                .given("Biomarker")
                                .cpt(0.80, 0.20,
                                     0.15, 0.85)
                            .buildJunctionTree());

            // Set evidence on Biomarker and propagate.
            model.setHardEvidence("Biomarker", "positive");
            model.globalUpdate();

            // Sensitivity of Biomarker on Disease: how much would removing
            // the biomarker evidence change our disease posterior?
            double sens = model.sensitivity("Biomarker", "Disease");
            assertThat(sens)
                    .as("Removing strong biomarker evidence significantly changes disease posterior")
                    .isGreaterThan(0.1);
        }

        private BayesInstance<?> buildMonitoredModel() {
            return new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Disease", "present", "absent").prior(0.10, 0.90)
                            .variable("Symptom", "present", "absent")
                                .given("Disease")
                                .cpt(0.80, 0.20,
                                     0.10, 0.90)
                            .buildJunctionTree());
        }
    }
}
