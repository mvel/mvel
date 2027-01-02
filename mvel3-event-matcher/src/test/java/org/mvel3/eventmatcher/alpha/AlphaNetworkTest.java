package org.mvel3.eventmatcher.alpha;

import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.assertj.core.api.Assertions.assertThat;

class AlphaNetworkTest {

    @Test
    void singleFieldSingleNode_temperatureAlert() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "overheat", 0), "overheat");

        BitSet result = new BitSet();
        network.evaluateInto("temperature", 105.0, result);
        assertThat(result.get(0)).isTrue();

        result.clear();
        network.evaluateInto("temperature", 95.0, result);
        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void multipleNodesSameField_orSemantics() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "overheat", 0), "overheat");
        network.addNode("temperature", NumericRangeNode.lessThan(0.0, "freezing", 1), "freezing");

        BitSet result = new BitSet();
        network.evaluateInto("temperature", 105.0, result);
        assertThat(result.get(0)).isTrue();
        assertThat(result.get(1)).isFalse();

        result.clear();
        network.evaluateInto("temperature", -5.0, result);
        assertThat(result.get(0)).isFalse();
        assertThat(result.get(1)).isTrue();

        result.clear();
        network.evaluateInto("temperature", 50.0, result);
        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void unknownField_emptyResult() {
        var network = new AlphaNetwork<String>();
        network.addNode("temperature", NumericRangeNode.greaterThan(100.0, "alert", 0), "alert");

        BitSet result = new BitSet();
        network.evaluateInto("pressure", 200.0, result);
        assertThat(result.isEmpty()).isTrue();
    }

    @Test
    void containsMatch_matchingValue() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 105.0, 0)).isTrue();
    }

    @Test
    void containsMatch_nonMatchingValue() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 95.0, 0)).isFalse();
    }

    @Test
    void containsMatch_unknownRule() {
        var network = new AlphaNetwork<String>();
        var node    = NumericRangeNode.<String>greaterThan(100.0, "temp-rule", 0);
        network.addNode("temperature", node, "temp-rule");

        assertThat(network.containsMatch("temperature", 105.0, 1)).isFalse();
    }
}
