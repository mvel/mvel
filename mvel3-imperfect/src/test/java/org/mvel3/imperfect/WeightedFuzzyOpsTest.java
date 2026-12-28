package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyOps;
import org.mvel3.imperfect.fuzzy.FuzzyValue;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Theme: a building climate control system combines sensor readings with
 * different importance and strictness levels. The blend operator controls
 * how strictly ALL conditions must be met vs ANY condition sufficing.
 * The compensatory AND provides a less aggressive conjunction than min.
 */
class WeightedFuzzyOpsTest {

    // --- blend ---

    @Test
    void blend_pureAndEqualsMin() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.4, "humid");
        var result = FuzzyValue.blend(a, b, 1.0);
        assertThat(result.degree()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void blend_pureOrEqualsMax() {
        var a = new FuzzyValue(0.7, "hot");
        var b = new FuzzyValue(0.4, "humid");
        var result = FuzzyValue.blend(a, b, 0.0);
        assertThat(result.degree()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void blend_halfwayIsAverage() {
        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.2, "humid");
        var result = FuzzyValue.blend(a, b, 0.5);
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void blend_withImportanceWeights() {
        var a = new FuzzyValue(0.6, "hot");
        var b = new FuzzyValue(0.8, "humid");
        var result = FuzzyValue.blend(a, b, 1.0, 1.0, 0.0);
        assertThat(result.degree()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void blend_zeroImportanceMakesOperandSatisfied() {
        var a = new FuzzyValue(0.1, "hot");
        var b = new FuzzyValue(0.9, "humid");
        var result = FuzzyValue.blend(a, b, 1.0, 0.0, 1.0);
        assertThat(result.degree()).isCloseTo(0.9, within(1e-10));
    }

    @Test
    void blend_invalidAndnessThrows() {
        var a = new FuzzyValue(0.5, "hot");
        var b = new FuzzyValue(0.5, "humid");
        assertThatThrownBy(() -> FuzzyValue.blend(a, b, 1.5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FuzzyValue.blend(a, b, -0.1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- cand ---

    @Test
    void cand_geometricMean() {
        var a = new FuzzyValue(0.64, "hot");
        var b = new FuzzyValue(1.0, "humid");
        var result = FuzzyValue.cand(a, b);
        assertThat(result.degree()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void cand_bothFullyActivated() {
        var a = new FuzzyValue(1.0, "hot");
        var b = new FuzzyValue(1.0, "humid");
        var result = FuzzyValue.cand(a, b);
        assertThat(result.degree()).isEqualTo(1.0);
    }

    @Test
    void cand_oneZeroGivesZero() {
        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.0, "humid");
        var result = FuzzyValue.cand(a, b);
        assertThat(result.degree()).isEqualTo(0.0);
    }

    @Test
    void cand_zimmermannZysno_gammaOne_isProduct() {
        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.5, "humid");
        var result = FuzzyValue.cand(a, b, 1.0);
        assertThat(result.degree()).isCloseTo(0.4, within(1e-10));
    }

    @Test
    void cand_zimmermannZysno_gammaZero_isProbOr() {
        var a = new FuzzyValue(0.8, "hot");
        var b = new FuzzyValue(0.5, "humid");
        var result = FuzzyValue.cand(a, b, 0.0);
        assertThat(result.degree()).isCloseTo(0.9, within(1e-10));
    }

    @Test
    void cand_withImportanceWeights() {
        var a = new FuzzyValue(0.5, "hot");
        var b = new FuzzyValue(0.5, "humid");
        var result = FuzzyValue.cand(a, b, 1.0, 1.0, 0.0);
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void cand_invalidGammaThrows() {
        var a = new FuzzyValue(0.5, "hot");
        var b = new FuzzyValue(0.5, "humid");
        assertThatThrownBy(() -> FuzzyValue.cand(a, b, 1.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- OWA ---

    @Test
    void owa_weightsDescending_equalsMax() {
        var values = List.of(
                new FuzzyValue(0.3, "low"),
                new FuzzyValue(0.8, "high"));
        var result = FuzzyOps.owa(values, new double[]{1.0, 0.0});
        assertThat(result.degree()).isCloseTo(0.8, within(1e-10));
    }

    @Test
    void owa_weightsAscending_equalsMin() {
        var values = List.of(
                new FuzzyValue(0.3, "low"),
                new FuzzyValue(0.8, "high"));
        var result = FuzzyOps.owa(values, new double[]{0.0, 1.0});
        assertThat(result.degree()).isCloseTo(0.3, within(1e-10));
    }

    @Test
    void owa_equalWeights_isAverage() {
        var values = List.of(
                new FuzzyValue(0.2, "a"),
                new FuzzyValue(0.6, "b"),
                new FuzzyValue(1.0, "c"));
        var result = FuzzyOps.owa(values, new double[]{1.0 / 3, 1.0 / 3, 1.0 / 3});
        assertThat(result.degree()).isCloseTo(0.6, within(1e-10));
    }

    @Test
    void owa_weightLengthMismatchThrows() {
        var values = List.of(new FuzzyValue(0.5, "a"));
        assertThatThrownBy(() -> FuzzyOps.owa(values, new double[]{0.5, 0.5}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void owa_weightsSumNotOneThrows() {
        var values = List.of(
                new FuzzyValue(0.5, "a"),
                new FuzzyValue(0.5, "b"));
        assertThatThrownBy(() -> FuzzyOps.owa(values, new double[]{0.3, 0.3}))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
