package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Theme: a building climate control system decides what fan speed (0-100%)
 * to set based on temperature readings. Output sets represent fan speed
 * levels: OFF, LOW, MEDIUM, HIGH, FULL.
 */
class DefuzzificationTest {

    static final TriangularMembership OFF    = new TriangularMembership("off", 0, 0, 20);
    static final TriangularMembership LOW    = new TriangularMembership("low", 15, 27.5, 40);
    static final TriangularMembership MEDIUM = new TriangularMembership("medium", 30, 45, 60);
    static final TriangularMembership HIGH   = new TriangularMembership("high", 50, 67.5, 85);
    static final TriangularMembership FULL   = new TriangularMembership("full", 75, 100, 100);

    // --- Centroid ---

    @Test
    void centroid_singleFullTriangle() {
        var activations = List.of(new FuzzyValue(1.0, "medium", MEDIUM));
        double result = Defuzzifier.centroid().defuzzify(activations);
        assertThat(result).isCloseTo(45.0, within(1e-6));
    }

    @Test
    void centroid_twoSetsShiftsTowardStronger() {
        var activations = List.of(
                new FuzzyValue(0.8, "low", LOW),
                new FuzzyValue(0.3, "high", HIGH));
        double result = Defuzzifier.centroid().defuzzify(activations);
        assertThat(result).isLessThan(45.0);
        assertThat(result).isGreaterThan(27.5);
    }

    @Test
    void centroid_symmetricActivationsGiveMidpoint() {
        // LOW (span 25) and HIGH (span 35) activated equally — HIGH has more area,
        // so centroid shifts past the peak midpoint toward HIGH
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double result = Defuzzifier.centroid().defuzzify(activations);
        assertThat(result).isGreaterThan(LOW.peak());
        assertThat(result).isLessThan(HIGH.peak());
    }

    // --- Bisector ---

    @Test
    void bisector_symmetricTriangleEqualsCentroid() {
        var activations = List.of(new FuzzyValue(1.0, "medium", MEDIUM));
        double centroid = Defuzzifier.centroid().defuzzify(activations);
        double bisector = Defuzzifier.bisector().defuzzify(activations);
        assertThat(bisector).isCloseTo(centroid, within(1e-3));
    }

    @Test
    void bisector_splitsAreaInHalf() {
        var activations = List.of(new FuzzyValue(1.0, "low", LOW));
        double result = Defuzzifier.bisector().defuzzify(activations);
        assertThat(result).isGreaterThan(LOW.domain()[0]);
        assertThat(result).isLessThan(LOW.domain()[1]);
    }

    // --- Mean of Maximum ---

    @Test
    void meanOfMaximum_singleTriangleReturnsCenter() {
        var activations = List.of(new FuzzyValue(1.0, "medium", MEDIUM));
        double result = Defuzzifier.meanOfMaximum().defuzzify(activations);
        assertThat(result).isCloseTo(45.0, within(1.0));
    }

    @Test
    void meanOfMaximum_twoEqualSetsAveragesMaxima() {
        // Both clipped to 0.5 — each has a plateau where membership equals 0.5.
        // HIGH's plateau is wider (17.5 vs 12.5), so the mean of all maximum
        // x-values skews past the peak midpoint toward HIGH.
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double result = Defuzzifier.meanOfMaximum().defuzzify(activations);
        assertThat(result).isGreaterThan(LOW.peak());
        assertThat(result).isLessThan(HIGH.peak());
    }

    // --- Weighted Average ---

    @Test
    void weightedAverage_singleSetReturnsPeak() {
        var activations = List.of(new FuzzyValue(0.8, "medium", MEDIUM));
        double result = Defuzzifier.weightedAverage().defuzzify(activations);
        assertThat(result).isEqualTo(45.0);
    }

    @Test
    void weightedAverage_twoSetsWeightedMean() {
        var activations = List.of(
                new FuzzyValue(0.8, "low", LOW),
                new FuzzyValue(0.2, "high", HIGH));
        double result = Defuzzifier.weightedAverage().defuzzify(activations);
        assertThat(result).isCloseTo(35.5, within(1e-10));
    }

    @Test
    void weightedAverage_equalWeightsGivesMidpoint() {
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double result = Defuzzifier.weightedAverage().defuzzify(activations);
        double midpoint = (LOW.peak() + HIGH.peak()) / 2.0;
        assertThat(result).isCloseTo(midpoint, within(1e-10));
    }

    // --- Smallest of Maximum ---

    @Test
    void smallestOfMaximum_singleTriangleReturnsPeak() {
        var activations = List.of(new FuzzyValue(1.0, "medium", MEDIUM));
        double result = Defuzzifier.smallestOfMaximum().defuzzify(activations);
        assertThat(result).isCloseTo(45.0, within(1.0));
    }

    @Test
    void smallestOfMaximum_twoEqualSetsReturnsLeftmost() {
        // LOW peak at 27.5, HIGH peak at 67.5 — both clipped to 0.5
        // SOM returns the leftmost x where aggregated membership = 0.5
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double result = Defuzzifier.smallestOfMaximum().defuzzify(activations);
        assertThat(result).isLessThan(LOW.peak());
        assertThat(result).isGreaterThanOrEqualTo(LOW.domain()[0]);
    }

    // --- Largest of Maximum ---

    @Test
    void largestOfMaximum_singleTriangleReturnsPeak() {
        var activations = List.of(new FuzzyValue(1.0, "medium", MEDIUM));
        double result = Defuzzifier.largestOfMaximum().defuzzify(activations);
        assertThat(result).isCloseTo(45.0, within(1.0));
    }

    @Test
    void largestOfMaximum_twoEqualSetsReturnsRightmost() {
        // LOW peak at 27.5, HIGH peak at 67.5 — both clipped to 0.5
        // LOM returns the rightmost x where aggregated membership = 0.5
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double result = Defuzzifier.largestOfMaximum().defuzzify(activations);
        assertThat(result).isGreaterThan(HIGH.peak());
        assertThat(result).isLessThanOrEqualTo(HIGH.domain()[1]);
    }

    // --- SOM/MOM/LOM invariant ---

    @Test
    void somMomLom_bracketingInvariant() {
        var activations = List.of(
                new FuzzyValue(0.5, "low", LOW),
                new FuzzyValue(0.5, "high", HIGH));
        double som = Defuzzifier.smallestOfMaximum().defuzzify(activations);
        double mom = Defuzzifier.meanOfMaximum().defuzzify(activations);
        double lom = Defuzzifier.largestOfMaximum().defuzzify(activations);
        assertThat(som).isLessThanOrEqualTo(mom);
        assertThat(mom).isLessThanOrEqualTo(lom);
    }

    // --- Error handling ---

    @Test
    void emptyActivationsThrows() {
        assertThatThrownBy(() -> Defuzzifier.centroid().defuzzify(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nullSourceThrows() {
        var fv = new FuzzyValue(0.5, "medium");
        assertThatThrownBy(() -> Defuzzifier.centroid().defuzzify(List.of(fv)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("medium");
    }

    @Test
    void weightedAverage_allZeroDegreesThrows() {
        var activations = List.of(new FuzzyValue(0.0, "medium", MEDIUM));
        assertThatThrownBy(() -> Defuzzifier.weightedAverage().defuzzify(activations))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- FuzzyProfile convenience ---

    @Test
    void profileDefuzzify() {
        var values = List.of(
                new FuzzyValue(0.8, "low", LOW),
                new FuzzyValue(0.2, "high", HIGH),
                new FuzzyValue(0.0, "off", OFF));
        var profile = new FuzzyProfile(values);
        double result = profile.defuzzify(Defuzzifier.weightedAverage());
        assertThat(result).isCloseTo(35.5, within(1e-10));
    }
}
