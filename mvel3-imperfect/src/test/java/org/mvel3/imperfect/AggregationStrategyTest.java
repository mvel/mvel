package org.mvel3.imperfect;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.fuzzy.FuzzyValue;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Theme: a building climate control system has multiple rules that
 * independently activate the "high cooling" output set. Aggregation
 * combines these activations before defuzzification decides fan speed.
 */
class AggregationStrategyTest {

    static final TriangularMembership HIGH_COOLING =
            new TriangularMembership("high", 50, 75, 100);

    private FuzzyValue fv(double degree) {
        return new FuzzyValue(degree, "high", HIGH_COOLING);
    }

    // --- Max ---

    @Test
    void max_picksDominantRule() {
        // Rule 1: hot room (0.7), Rule 2: sunny afternoon (0.4)
        // Max picks the strongest signal
        var result = AggregationStrategy.max().aggregate(List.of(fv(0.7), fv(0.4)));
        assertThat(result.degree()).isEqualTo(0.7);
        assertThat(result.setName()).isEqualTo("high");
        assertThat(result.source()).isSameAs(HIGH_COOLING);
    }

    @Test
    void max_singleValue() {
        var result = AggregationStrategy.max().aggregate(List.of(fv(0.5)));
        assertThat(result.degree()).isEqualTo(0.5);
    }

    // --- Probabilistic OR ---

    @Test
    void probabilisticOr_twoRules() {
        // P(A or B) = 1 - (1-0.7)(1-0.4) = 1 - 0.3*0.6 = 1 - 0.18 = 0.82
        var result = AggregationStrategy.probabilisticOr().aggregate(List.of(fv(0.7), fv(0.4)));
        assertThat(result.degree()).isCloseTo(0.82, within(1e-10));
    }

    @Test
    void probabilisticOr_fullActivation() {
        // If any rule is 1.0, result is 1.0
        var result = AggregationStrategy.probabilisticOr().aggregate(List.of(fv(1.0), fv(0.4)));
        assertThat(result.degree()).isEqualTo(1.0);
    }

    @Test
    void probabilisticOr_zeroActivation() {
        // All zero → zero
        var result = AggregationStrategy.probabilisticOr().aggregate(List.of(fv(0.0), fv(0.0)));
        assertThat(result.degree()).isEqualTo(0.0);
    }

    // --- Bounded Sum ---

    @Test
    void boundedSum_belowOne() {
        // 0.3 + 0.4 = 0.7, below 1.0 → no capping
        var result = AggregationStrategy.boundedSum().aggregate(List.of(fv(0.3), fv(0.4)));
        assertThat(result.degree()).isCloseTo(0.7, within(1e-10));
    }

    @Test
    void boundedSum_capsAtOne() {
        // 0.7 + 0.5 = 1.2, capped to 1.0
        var result = AggregationStrategy.boundedSum().aggregate(List.of(fv(0.7), fv(0.5)));
        assertThat(result.degree()).isEqualTo(1.0);
    }

    // --- Normalized Sum ---

    @Test
    void normalizedSum_averagesDegrees() {
        // (0.7 + 0.3) / 2 = 0.5
        var result = AggregationStrategy.normalizedSum().aggregate(List.of(fv(0.7), fv(0.3)));
        assertThat(result.degree()).isCloseTo(0.5, within(1e-10));
    }

    @Test
    void normalizedSum_singleValueUnchanged() {
        var result = AggregationStrategy.normalizedSum().aggregate(List.of(fv(0.8)));
        assertThat(result.degree()).isEqualTo(0.8);
    }

    @Test
    void normalizedSum_threeRules() {
        // (0.6 + 0.4 + 0.8) / 3 = 0.6
        var result = AggregationStrategy.normalizedSum().aggregate(
                List.of(fv(0.6), fv(0.4), fv(0.8)));
        assertThat(result.degree()).isCloseTo(0.6, within(1e-10));
    }

    // --- Error handling ---

    @Test
    void emptyListThrows() {
        assertThatThrownBy(() -> AggregationStrategy.max().aggregate(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- Preserves set identity ---

    @Test
    void allStrategiesPreserveSetNameAndSource() {
        var inputs = List.of(fv(0.6), fv(0.4));
        for (var strategy : List.of(
                AggregationStrategy.max(),
                AggregationStrategy.probabilisticOr(),
                AggregationStrategy.boundedSum(),
                AggregationStrategy.normalizedSum())) {
            var result = strategy.aggregate(inputs);
            assertThat(result.setName()).isEqualTo("high");
            assertThat(result.source()).isSameAs(HIGH_COOLING);
        }
    }
}
