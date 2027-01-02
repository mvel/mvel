package org.mvel3.eventmatcher.alpha;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NumericRangeNodeTest {

    @Test
    void temperatureAboveThreshold_greaterThan() {
        var node = NumericRangeNode.<String>greaterThan(100.0, "overheat-alert", 0);

        assertThat(node.evaluate(105.0)).containsExactly("overheat-alert");
        assertThat(node.evaluate(100.0)).isEmpty();
        assertThat(node.evaluate(99.9)).isEmpty();
    }

    @Test
    void inventoryBelowReorderPoint_lessThanOrEqual() {
        var node = NumericRangeNode.<String>lessThanOrEqual(10.0, "reorder-alert", 0);

        assertThat(node.evaluate(10.0)).containsExactly("reorder-alert");
        assertThat(node.evaluate(5.0)).containsExactly("reorder-alert");
        assertThat(node.evaluate(11.0)).isEmpty();
    }

    @Test
    void bloodPressureNormalRange_compound() {
        var node = NumericRangeNode.<String>between(90.0, true, 120.0, true, "normal-bp", 0);

        assertThat(node.evaluate(90.0)).containsExactly("normal-bp");
        assertThat(node.evaluate(110.0)).containsExactly("normal-bp");
        assertThat(node.evaluate(120.0)).containsExactly("normal-bp");
        assertThat(node.evaluate(89.9)).isEmpty();
        assertThat(node.evaluate(120.1)).isEmpty();
    }

    @Test
    void exactNumericMatch_priceCheck() {
        var node = NumericRangeNode.<String>equalTo(29.99, "price-match", 0);

        assertThat(node.evaluate(29.99)).containsExactly("price-match");
        assertThat(node.evaluate(30.0)).isEmpty();
    }

    @Test
    void nonNumericValue_noMatchNoException() {
        var node = NumericRangeNode.<String>greaterThan(100.0, "alert", 0);

        assertThat(node.evaluate("not-a-number")).isEmpty();
        assertThat(node.evaluate(null)).isEmpty();
    }

    @Test
    void integerInput_promotedToDouble() {
        var node = NumericRangeNode.<String>greaterThan(50.0, "threshold", 0);

        assertThat(node.evaluate(60)).containsExactly("threshold");
        assertThat(node.evaluate(40)).isEmpty();
    }

    @Test
    void openBounds_between() {
        var node = NumericRangeNode.<String>between(0.0, false, 100.0, false, "open-range", 0);

        assertThat(node.evaluate(0.0)).isEmpty();
        assertThat(node.evaluate(0.001)).containsExactly("open-range");
        assertThat(node.evaluate(100.0)).isEmpty();
        assertThat(node.evaluate(99.999)).containsExactly("open-range");
    }

    @Test
    void getRule_returnsConstructionRule() {
        var node = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        assertThat(node.getRule()).isEqualTo("temp-rule");
    }

    @Test
    void test_trueForValueInRange() {
        var node = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        assertThat(node.test(105.0)).isTrue();
    }

    @Test
    void test_falseForValueOutOfRange() {
        var node = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        assertThat(node.test(95.0)).isFalse();
    }
}
