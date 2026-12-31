package org.mvel3.eventmatcher.alpha;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AlphaNetworkTest {

    @Test
    void singleFieldSingleNode_temperatureAlert() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "overheat"), "overheat");

        assertThat(network.evaluate("temperature", 105.0)).containsExactly("overheat");
        assertThat(network.evaluate("temperature", 95.0)).isEmpty();
    }

    @Test
    void multipleNodesAcrossFields_andSemantics() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "critical"), "critical");
        network.addNode("pressure", NumericRangeNode.lessThan(50.0, "critical"), "critical");

        assertThat(network.evaluateAll(Map.of("temperature", 105.0, "pressure", 45.0)))
            .containsExactly("critical");
        assertThat(network.evaluateAll(Map.of("temperature", 105.0, "pressure", 55.0)))
            .as("pressure constraint not met — AND fails")
            .isEmpty();
    }

    @Test
    void multipleNodesSameField_orSemantics() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "overheat"), "overheat");
        network.addNode("temperature", NumericRangeNode.lessThan(0.0, "freezing"), "freezing");

        assertThat(network.evaluate("temperature", 105.0)).containsExactly("overheat");
        assertThat(network.evaluate("temperature", -5.0)).containsExactly("freezing");
        assertThat(network.evaluate("temperature", 50.0)).isEmpty();
    }

    @Test
    void unknownField_emptyResult() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "alert"), "alert");

        assertThat(network.evaluate("pressure", 200.0)).isEmpty();
    }

    @Test
    void emptyNetwork_emptyResult() {
        var network = new AlphaNetwork<String>();
        assertThat(network.evaluateAll(Map.of("temperature", 105.0))).isEmpty();
    }

    @Test
    void containsMatch_matchingValue() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule");
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 105.0, "temp-rule")).isTrue();
    }

    @Test
    void containsMatch_nonMatchingValue() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule");
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 95.0, "temp-rule")).isFalse();
    }

    @Test
    void containsMatch_unknownRule() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule");
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 105.0, "other-rule")).isFalse();
    }
}
