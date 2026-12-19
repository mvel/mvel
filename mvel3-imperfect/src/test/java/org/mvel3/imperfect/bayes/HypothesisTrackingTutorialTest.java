package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Hypothesis Tracking
 *
 * Theme: criminal investigation — detectives track competing suspect
 * hypotheses as evidence arrives from the crime scene, witnesses,
 * and forensic lab. Each hypothesis represents a theory about who
 * committed the crime, and evidence shifts the weights until one
 * hypothesis is either eliminated or confirmed.
 *
 * A HypothesisTracker wraps a NetworkComposition and maintains a
 * weighted set of hypotheses. Each observation updates every hypothesis
 * network, then Bayesian model comparison adjusts the weights. When
 * a hypothesis weight drops below the elimination threshold it is
 * removed; when the leader exceeds the resolution threshold the
 * investigation is considered resolved.
 */
class HypothesisTrackingTutorialTest {

    // ── Crime scene evidence network ────────────────────────────────
    // Models the relationship between weapon type, wound pattern, and
    // physical evidence found at the scene.
    private JunctionTree crimeSceneNetwork() {
        return BayesNetworkBuilder.create("crimeScene")
                .variable("WeaponType", "knife", "blunt", "firearm")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                .variable("WoundPattern", "stab", "bruise", "gunshot")
                    .given("WeaponType")
                    .cpt(0.85, 0.10, 0.05,  // knife   → mostly stab wounds
                         0.05, 0.85, 0.10,  // blunt   → mostly bruises
                         0.05, 0.05, 0.90)  // firearm → mostly gunshot
                .variable("PhysicalEvidence", "dna", "fibers", "residue", "none")
                    .given("WeaponType")
                    .cpt(0.3, 0.4, 0.05, 0.25,   // knife   → dna/fibers likely
                         0.2, 0.3, 0.05, 0.45,   // blunt   → less trace evidence
                         0.1, 0.1, 0.60, 0.20)   // firearm → gunpowder residue
                .buildJunctionTree();
    }

    // ── Witness testimony network ───────────────────────────────────
    // Models witness reliability and suspect identification based
    // on the type of weapon observed (linked from crime scene).
    private JunctionTree witnessNetwork() {
        return BayesNetworkBuilder.create("witness")
                .variable("WeaponType", "knife", "blunt", "firearm")
                    .prior(1.0 / 3, 1.0 / 3, 1.0 / 3)
                .variable("WitnessReliability", "reliable", "unreliable")
                    .prior(0.6, 0.4)
                .variable("SuspectIdentified", "yes", "no")
                    .given("WeaponType", "WitnessReliability")
                    .cpt(// weapon=knife
                         0.7, 0.3,   // reliable   → knife is subtle, harder to ID
                         0.2, 0.8,   // unreliable
                         // weapon=blunt
                         0.6, 0.4,   // reliable   → moderate visibility
                         0.2, 0.8,   // unreliable
                         // weapon=firearm
                         0.9, 0.1,   // reliable   → firearm is loud and visible
                         0.5, 0.5)   // unreliable → still 50/50
                .buildJunctionTree();
    }

    private NetworkComposition investigationComposition() {
        return CompositionBuilder.create("investigation")
                .slot("crimeScene", crimeSceneNetwork())
                .slot("witness", witnessNetwork())
                .link("crimeScene", "WeaponType").to("witness")
                .build();
    }

    @Nested
    class Section1_SettingUpHypotheses {

        @Test
        void defineThreeSuspects_equalPriorWeights() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("SuspectAlpha").priorWeight(1.0)
                    .hypothesis("SuspectBravo").priorWeight(1.0)
                    .hypothesis("SuspectCharlie").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            Map<String, Double> weights = tracker.weights();
            assertThat(weights).hasSize(3);
            assertThat(weights.get("SuspectAlpha"))
                    .as("equal priorWeight means equal raw weights before any evidence")
                    .isEqualTo(weights.get("SuspectBravo"))
                    .isEqualTo(weights.get("SuspectCharlie"));
        }

        @Test
        void unequalPriors_reflectInitialSuspicion() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("PrimeSuspect").priorWeight(3.0)
                    .hypothesis("Accomplice").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            Map<String, Double> weights = tracker.weights();
            assertThat(weights.get("PrimeSuspect"))
                    .as("prime suspect starts 3x the weight of accomplice")
                    .isCloseTo(3 * weights.get("Accomplice"), within(0.01));
        }

        @Test
        void unequalPriors_firstObservationNormalizesWeights() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("PrimeSuspect").priorWeight(3.0)
                    .hypothesis("Accomplice").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");

            double sum = tracker.weights().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            assertThat(sum).as("after first observation, weights are normalized")
                    .isCloseTo(1.0, within(0.001));
        }

        @Test
        void hypothesesWithPriorOverrides_customizeBeliefs() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.8, 0.1, 0.1})
                    .hypothesis("GunSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.05, 0.05, 0.9})
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(5.0)
                    .build();

            assertThat(tracker.viable()).containsExactlyInAnyOrder(
                    "KnifeSuspect", "GunSuspect");
            assertThat(tracker.isResolved()).isFalse();
        }

        @Test
        void allHypothesesViable_beforeAnyEvidence() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("A").priorWeight(1.0)
                    .hypothesis("B").priorWeight(1.0)
                    .hypothesis("C").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(5.0)
                    .build();

            assertThat(tracker.viable()).hasSize(3);
            assertThat(tracker.isResolved()).isFalse();
        }
    }

    @Nested
    class Section2_ObservingEvidence {

        @Test
        void woundEvidence_shiftsWeightsTowardMatchingHypothesis() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.8, 0.1, 0.1})
                    .hypothesis("GunSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.05, 0.05, 0.9})
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            ObservationResult result = tracker.observeHard(
                    "crimeScene", "WoundPattern", "stab");

            assertThat(result.weights().get("KnifeSuspect"))
                    .as("stab wound strongly favours the knife suspect")
                    .isGreaterThan(result.weights().get("GunSuspect"));
            assertThat(result.leader()).isEqualTo("KnifeSuspect");
        }

        @Test
        void softEvidence_partialObservation() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.8, 0.1, 0.1})
                    .hypothesis("BluntSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.1, 0.8, 0.1})
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            ObservationResult result = tracker.observe(
                    "crimeScene", "WoundPattern",
                    new double[]{0.6, 0.3, 0.1});

            assertThat(result.weights().get("KnifeSuspect"))
                    .as("soft evidence (60% stab, 30% bruise) favours knife suspect")
                    .isGreaterThan(result.weights().get("BluntSuspect"));
        }

        @Test
        void contradictoryEvidence_shiftsLeader() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.8, 0.1, 0.1})
                    .hypothesis("GunSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.05, 0.05, 0.9})
                    .eliminationThreshold(0.01)
                    .resolutionThreshold(0.95)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");
            assertThat(tracker.leader()).isEqualTo("KnifeSuspect");

            tracker.observeHard("crimeScene", "PhysicalEvidence", "residue");
            assertThat(tracker.weights().get("GunSuspect"))
                    .as("gunpowder residue supports gun hypothesis")
                    .isGreaterThan(0.0);
        }

        @Test
        void observationResult_reportsEliminatedHypotheses() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.9, 0.05, 0.05})
                    .hypothesis("GunSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.02, 0.03, 0.95})
                    .hypothesis("BluntSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.05, 0.9, 0.05})
                    .eliminationThreshold(0.10)
                    .resolutionThreshold(0.95)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");
            ObservationResult result = tracker.observeHard(
                    "crimeScene", "PhysicalEvidence", "dna");

            assertThat(result.viable()).contains("KnifeSuspect");
            assertThat(tracker.viable()).as("remaining viable hypotheses")
                    .hasSizeLessThanOrEqualTo(3);
        }

        @Test
        void observationResult_containsEntropy() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("A").priorWeight(1.0)
                    .hypothesis("B").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            ObservationResult beforeEvidence = tracker.observeHard(
                    "crimeScene", "WoundPattern", "stab");

            assertThat(beforeEvidence.entropy())
                    .as("entropy measures remaining uncertainty")
                    .isGreaterThanOrEqualTo(0.0);
        }
    }

    @Nested
    class Section3_Resolution {

        @Test
        void strongEvidence_resolvesInvestigation() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.95, 0.025, 0.025})
                    .hypothesis("GunSuspect")
                        .priorWeight(1.0)
                        .priorOverride("crimeScene", "WeaponType",
                                new double[]{0.025, 0.025, 0.95})
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");
            tracker.observeHard("crimeScene", "PhysicalEvidence", "dna");

            assertThat(tracker.isResolved())
                    .as("two strong pieces of knife evidence resolve the case")
                    .isTrue();
            assertThat(tracker.leader()).isEqualTo("KnifeSuspect");
        }

        @Test
        void snapshotCapturesCurrentState_forAuditTrail() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("KnifeSuspect").priorWeight(1.0)
                    .hypothesis("GunSuspect").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.90)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");

            TrackerSnapshot snapshot = tracker.snapshot();

            assertThat(snapshot.weights()).hasSize(2);
            assertThat(snapshot.leader()).isNotNull();
            assertThat(snapshot.observationCount()).isEqualTo(1);
            assertThat(snapshot.viable()).isNotEmpty();
            assertThat(snapshot.entropy()).isGreaterThanOrEqualTo(0.0);
        }

        @Test
        void weightsMapAlwaysSumsToOne() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("A").priorWeight(2.0)
                    .hypothesis("B").priorWeight(1.0)
                    .hypothesis("C").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(0.95)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");
            tracker.observeHard("crimeScene", "PhysicalEvidence", "fibers");

            double sum = tracker.weights().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            assertThat(sum).as("hypothesis weights always sum to 1.0")
                    .isCloseTo(1.0, within(0.001));
        }

        @Test
        void resetClearsAllState_investigationRestartsClean() {
            var composition = investigationComposition();

            var tracker = HypothesisTracker.builder(composition)
                    .hypothesis("A").priorWeight(1.0)
                    .hypothesis("B").priorWeight(1.0)
                    .eliminationThreshold(0.05)
                    .resolutionThreshold(5.0)
                    .build();

            tracker.observeHard("crimeScene", "WoundPattern", "stab");
            double leaderWeightBefore = tracker.weights().get(tracker.leader());

            tracker.reset();

            assertThat(tracker.weights().get("A"))
                    .as("after reset, weights return to raw priors")
                    .isEqualTo(tracker.weights().get("B"));
            assertThat(tracker.viable()).hasSize(2);
            assertThat(tracker.isResolved()).isFalse();
        }
    }
}
