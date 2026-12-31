package org.mvel3.eventmatcher.expr;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExpressionNodeTest {

    @Test
    void numericRangeExpression_inventoryCount() {
        var node = ExpressionNode.<String>compile("value > 0 && value <= 5", "low-stock");

        assertThat(node.evaluate(3)).containsExactly("low-stock");
        assertThat(node.evaluate(0)).isEmpty();
        assertThat(node.evaluate(6)).isEmpty();
    }

    @Test
    void stringMethodExpression_awsPrefix() {
        var node = ExpressionNode.<String>compile(
            "value.startsWith(\"AWS\")", "aws-event");

        assertThat(node.evaluate("AWS-EC2-Event")).containsExactly("aws-event");
        assertThat(node.evaluate("GCP-Event")).isEmpty();
    }

    @Test
    void booleanResult_exactComparison() {
        var node = ExpressionNode.<String>compile("value == 42", "answer");

        assertThat(node.evaluate(42)).containsExactly("answer");
        assertThat(node.evaluate(43)).isEmpty();
    }

    @Test
    void nullValue_noMatch() {
        var node = ExpressionNode.<String>compile("value > 0", "positive");

        assertThat(node.evaluate(null)).isEmpty();
    }
}
