package org.mvel3.eventmatcher.expr;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WhereClauseNodeTest {

    @Test
    void crossFieldComparison_cpuVsMemory() {
        var node = WhereClauseNode.<String>compile(
            "cpuUtil > memUtil", "cpu-bound", 0);

        Map<String, Object> event = Map.of("cpuUtil", 90.0, "memUtil", 40.0);
        assertThat(node.evaluate(event)).containsExactly("cpu-bound");

        Map<String, Object> balanced = Map.of("cpuUtil", 50.0, "memUtil", 50.0);
        assertThat(node.evaluate(balanced)).isEmpty();
    }

    @Test
    void compoundGuard_sumExceedsThreshold() {
        var node = WhereClauseNode.<String>compile(
            "cpu + mem > 160", "overloaded", 0);

        assertThat(node.evaluate(Map.of("cpu", 90.0, "mem", 80.0))).containsExactly("overloaded");
        assertThat(node.evaluate(Map.of("cpu", 80.0, "mem", 70.0))).isEmpty();
    }

    @Test
    void guardFails_emptySet() {
        var node = WhereClauseNode.<String>compile("x > 100", "big-x", 0);

        assertThat(node.evaluate(Map.of("x", 50))).isEmpty();
    }
}
