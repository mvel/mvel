package org.mvel3.eventmatcher.expr;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExpressionNodeTest {

    @Test
    void numericRangeExpression_inventoryCount() {
        var node = ExpressionNode.<String>compile("value > 0 && value <= 5", "low-stock", 0);

        assertThat(node.evaluate(3)).containsExactly("low-stock");
        assertThat(node.evaluate(0)).isEmpty();
        assertThat(node.evaluate(6)).isEmpty();
    }

    @Test
    void stringMethodExpression_awsPrefix() {
        var node = ExpressionNode.<String>compile(
            "value.startsWith(\"AWS\")", "aws-event", 0);

        assertThat(node.evaluate("AWS-EC2-Event")).containsExactly("aws-event");
        assertThat(node.evaluate("GCP-Event")).isEmpty();
    }

    @Test
    void booleanResult_exactComparison() {
        var node = ExpressionNode.<String>compile("value == 42", "answer", 0);

        assertThat(node.evaluate(42)).containsExactly("answer");
        assertThat(node.evaluate(43)).isEmpty();
    }

    @Test
    void nullValue_noMatch() {
        var node = ExpressionNode.<String>compile("value > 0", "positive", 0);

        assertThat(node.evaluate(null)).isEmpty();
    }

    @Test
    void getRule_returnsConstructionRule() {
        var node = ExpressionNode.<String>compile("value > 100.0", "temp-rule", 0);
        assertThat(node.getRule()).isEqualTo("temp-rule");
    }

    @Test
    void test_trueForMatchingValue() {
        var node = ExpressionNode.<String>compile("value > 100.0", "temp-rule", 0);
        assertThat(node.test(105.0)).isTrue();
    }

    @Test
    void test_falseForNonMatchingValue() {
        var node = ExpressionNode.<String>compile("value > 100.0", "temp-rule", 0);
        assertThat(node.test(95.0)).isFalse();
    }

    @Test
    void test_falseForNullValue() {
        var node = ExpressionNode.<String>compile("value > 100.0", "temp-rule", 0);
        assertThat(node.test(null)).isFalse();
    }
}
