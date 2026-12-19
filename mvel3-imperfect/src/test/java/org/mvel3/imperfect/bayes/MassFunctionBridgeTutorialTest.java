package org.mvel3.imperfect.bayes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.MassFunction;
import org.mvel3.imperfect.Probability;

import java.util.EnumSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Tutorial: Bridging Dempster-Shafer Evidence into Bayesian Networks
 *
 * Theme: a medical sensor fusion system. Multiple imperfect sensors
 * produce Dempster-Shafer mass functions (representing uncertainty
 * about what disease a patient has). The system feeds these into a
 * Bayesian network for diagnosis — the pignistic probability transform
 * converts DS evidence into the probability distributions that the
 * junction tree algorithm needs.
 *
 * Sections build progressively: basic pignistic transform, feeding
 * sensor evidence into a Bayesian network, and combining multiple
 * uncertain sensor readings.
 */
class MassFunctionBridgeTutorialTest {

    enum Disease { FLU, COLD, ALLERGY }

    // ── Section 1: Pignistic Probability Transform ─────────────────

    @Nested
    class PignisticTransform {

        @Test
        void binaryFrame_simpleEvidence() {
            // A blood test says "60% chance of flu, 10% chance of cold"
            // with 30% uncertainty (assigned to the full frame {FLU, COLD, ALLERGY}).
            //
            // Pignistic transform distributes ignorance equally among
            // the elements of each focal set:
            //   BetP(FLU) = 0.6 + 0.3/3 = 0.7
            //   BetP(COLD) = 0.1 + 0.3/3 = 0.2
            //   BetP(ALLERGY) = 0.0 + 0.3/3 = 0.1
            MassFunction<Disease> bloodTest = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.6,
                    EnumSet.of(Disease.COLD), 0.1));

            double[] betP = bloodTest.toPignisticDistribution(Disease.values());

            assertThat(betP[Disease.FLU.ordinal()])
                    .as("BetP(FLU) = 0.6 + 0.3/3")
                    .isCloseTo(0.7, within(0.001));
            assertThat(betP[Disease.COLD.ordinal()])
                    .as("BetP(COLD) = 0.1 + 0.3/3")
                    .isCloseTo(0.2, within(0.001));
            assertThat(betP[Disease.ALLERGY.ordinal()])
                    .as("BetP(ALLERGY) = 0.0 + 0.3/3")
                    .isCloseTo(0.1, within(0.001));
        }

        @Test
        void pignisticDistributionSumsToOne() {
            MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU, Disease.COLD), 0.4,
                    EnumSet.of(Disease.ALLERGY), 0.2));

            double[] betP = sensor.toPignisticDistribution(Disease.values());

            double sum = 0;
            for (double p : betP) { sum += p; }
            assertThat(sum).as("Pignistic distribution must sum to 1.0")
                    .isCloseTo(1.0, within(1e-9));
        }

        @Test
        void subsetFocalElement_dividesEquallyAmongMembers() {
            // A sensor that says "it's either flu or cold" with 80% mass,
            // and 20% ignorance across all three diseases.
            // The {FLU, COLD} mass splits equally between FLU and COLD.
            //   BetP(FLU) = 0.8/2 + 0.2/3 = 0.4 + 0.0667 ≈ 0.467
            //   BetP(COLD) = 0.8/2 + 0.2/3 = 0.4 + 0.0667 ≈ 0.467
            //   BetP(ALLERGY) = 0.2/3 ≈ 0.067
            MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU, Disease.COLD), 0.8));

            double[] betP = sensor.toPignisticDistribution(Disease.values());

            assertThat(betP[Disease.FLU.ordinal()])
                    .isCloseTo(0.4 + 1.0 / 15, within(0.001));
            assertThat(betP[Disease.COLD.ordinal()])
                    .isCloseTo(0.4 + 1.0 / 15, within(0.001));
            assertThat(betP[Disease.ALLERGY.ordinal()])
                    .isCloseTo(1.0 / 15, within(0.001));
        }

        @Test
        void vacuousMassFunction_uniformDistribution() {
            // A vacuous mass function (total ignorance) should produce
            // a uniform distribution — equal probability for each disease.
            MassFunction<Disease> vacuous = MassFunction.vacuous(Disease.class);

            double[] betP = vacuous.toPignisticDistribution(Disease.values());

            assertThat(betP[Disease.FLU.ordinal()])
                    .isCloseTo(1.0 / 3, within(1e-9));
            assertThat(betP[Disease.COLD.ordinal()])
                    .isCloseTo(1.0 / 3, within(1e-9));
            assertThat(betP[Disease.ALLERGY.ordinal()])
                    .isCloseTo(1.0 / 3, within(1e-9));
        }

        @Test
        void certainEvidence_deltaDistribution() {
            // A perfect sensor: 100% mass on {FLU}.
            // Pignistic transform gives all probability to FLU.
            MassFunction<Disease> certain = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 1.0));

            double[] betP = certain.toPignisticDistribution(Disease.values());

            assertThat(betP[Disease.FLU.ordinal()]).isCloseTo(1.0, within(1e-9));
            assertThat(betP[Disease.COLD.ordinal()]).isCloseTo(0.0, within(1e-9));
            assertThat(betP[Disease.ALLERGY.ordinal()]).isCloseTo(0.0, within(1e-9));
        }
    }

    // ── Section 2: Feeding DS Evidence into Bayesian Networks ──────

    @Nested
    class BayesianBridge {

        enum Symptom { PRESENT, ABSENT }

        @Test
        void massFunctionAsLikelihood_shiftsPosterior() {
            // A Bayesian network with two diseases. A sensor produces
            // a Dempster-Shafer mass function, which we convert to a
            // likelihood distribution for the network.
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "flu", "cold")
                                .prior(0.5, 0.5)
                            .buildJunctionTree());

            // Sensor says: 70% FLU, 10% COLD, 20% ignorance
            MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.7,
                    EnumSet.of(Disease.COLD), 0.1));

            // Convert to pignistic distribution and set as likelihood
            double[] betP = sensor.toPignisticDistribution(Disease.values());
            model.setEvidence("Diagnosis", new double[]{betP[0], betP[1]});
            model.globalUpdate();

            assertThat(model.posterior("Diagnosis", 0).value())
                    .as("FLU posterior should be > 0.5 after pro-FLU evidence")
                    .isGreaterThan(0.5);
        }

        @Test
        void setEvidenceFromMassFunction_convenienceMethod() {
            // The convenience method on BayesInstance does the
            // pignistic transform internally.
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "flu", "cold", "allergy")
                                .prior(0.33, 0.34, 0.33)
                            .buildJunctionTree());

            MassFunction<Disease> sensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.8));

            model.setEvidence("Diagnosis", sensor, Disease.values());
            model.globalUpdate();

            Probability fluPosterior = model.posterior("Diagnosis", 0);
            assertThat(fluPosterior.value())
                    .as("Strong FLU evidence → high FLU posterior")
                    .isGreaterThan(0.6);
        }
    }

    // ── Section 3: Sensor Fusion Pipeline ──────────────────────────

    @Nested
    class SensorFusionPipeline {

        @Test
        void combineTwoSensors_thenFeedToBayesNetwork() {
            // Two independent sensors observe a patient.
            // We combine them using Dempster's rule, then convert the
            // combined evidence to a probability distribution for the
            // Bayesian network.
            MassFunction<Disease> sensor1 = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.6,
                    EnumSet.of(Disease.COLD), 0.1));

            MassFunction<Disease> sensor2 = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.5,
                    EnumSet.of(Disease.ALLERGY), 0.2));

            MassFunction<Disease> combined = MassFunction.combine(sensor1, sensor2);

            // Both sensors agree on FLU — combined evidence should be
            // even stronger than either alone.
            double[] betP = combined.toPignisticDistribution(Disease.values());
            assertThat(betP[Disease.FLU.ordinal()])
                    .as("Two pro-FLU sensors → strong FLU probability")
                    .isGreaterThan(0.7);

            // Feed into a Bayesian network
            BayesInstance<?> model = new BayesInstance<>(
                    BayesNetworkBuilder.create()
                            .variable("Diagnosis", "flu", "cold", "allergy")
                                .prior(0.33, 0.34, 0.33)
                            .buildJunctionTree());

            model.setEvidence("Diagnosis", combined, Disease.values());
            model.globalUpdate();

            assertThat(model.posterior("Diagnosis", 0).value())
                    .as("Combined sensor evidence → high FLU posterior")
                    .isGreaterThan(0.7);
        }

        @Test
        void discountedSensor_weakensEvidence() {
            // A sensor with known reliability of 70% — we discount its
            // evidence before feeding it to the network.
            MassFunction<Disease> rawSensor = MassFunction.evidence(Map.of(
                    EnumSet.of(Disease.FLU), 0.9));

            MassFunction<Disease> discounted = MassFunction.discount(rawSensor, 0.7);

            double[] rawBetP = rawSensor.toPignisticDistribution(Disease.values());
            double[] discBetP = discounted.toPignisticDistribution(Disease.values());

            assertThat(discBetP[Disease.FLU.ordinal()])
                    .as("Discounted evidence should be weaker")
                    .isLessThan(rawBetP[Disease.FLU.ordinal()]);

            assertThat(discBetP[Disease.FLU.ordinal()])
                    .as("But still favors FLU")
                    .isGreaterThan(1.0 / 3);
        }
    }
}
