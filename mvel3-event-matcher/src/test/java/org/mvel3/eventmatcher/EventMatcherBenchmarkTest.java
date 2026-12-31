package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EventMatcherBenchmarkTest {

    @Test
    void exactMatchThroughput_100rules() {
        var matcher = EventMatcher.create();
        for (int i = 0; i < 100; i++) {
            matcher.addRule("rule-" + i,
                "{ source: \"source-" + i + "\" }");
        }

        Map<String, Object> event = Map.of("source", "source-50");

        assertThat(matcher.match(event)).containsExactly("rule-50");

        int warmup = 10_000;
        for (int i = 0; i < warmup; i++) {
            matcher.match(event);
        }

        int iterations = 100_000;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            matcher.match(event);
        }
        long elapsed = System.nanoTime() - start;

        double eventsPerSecond = (double) iterations / (elapsed / 1_000_000_000.0);
        System.out.printf("Exact match (100 rules): %.0f events/sec%n", eventsPerSecond);
        assertThat(eventsPerSecond).as("Should exceed 100K events/sec for exact match")
            .isGreaterThan(100_000);
    }

    @Test
    void exactMatchThroughput_1000rules() {
        var matcher = EventMatcher.create();
        for (int i = 0; i < 1_000; i++) {
            matcher.addRule("rule-" + i,
                "{ source: \"source-" + i + "\" }");
        }

        Map<String, Object> event = Map.of("source", "source-500");

        assertThat(matcher.match(event)).containsExactly("rule-500");

        int warmup = 10_000;
        for (int i = 0; i < warmup; i++) {
            matcher.match(event);
        }

        int iterations = 100_000;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            matcher.match(event);
        }
        long elapsed = System.nanoTime() - start;

        double eventsPerSecond = (double) iterations / (elapsed / 1_000_000_000.0);
        System.out.printf("Exact match (1000 rules): %.0f events/sec%n", eventsPerSecond);
        assertThat(eventsPerSecond).as("Should exceed 100K events/sec — O(value-length) not O(rules)")
            .isGreaterThan(100_000);
    }

    @Test
    void prefixMatchThroughput_100rules() {
        var matcher = EventMatcher.create();
        for (int i = 0; i < 100; i++) {
            matcher.addRule("rule-" + i,
                "{ source: prefix(\"prefix-" + i + ".\") }");
        }

        Map<String, Object> event = Map.of("source", "prefix-50.some-service");

        assertThat(matcher.match(event)).containsExactly("rule-50");

        int warmup = 10_000;
        for (int i = 0; i < warmup; i++) {
            matcher.match(event);
        }

        int iterations = 100_000;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            matcher.match(event);
        }
        long elapsed = System.nanoTime() - start;

        double eventsPerSecond = (double) iterations / (elapsed / 1_000_000_000.0);
        System.out.printf("Prefix match (100 rules): %.0f events/sec%n", eventsPerSecond);
        assertThat(eventsPerSecond).as("Should exceed 100K events/sec for prefix match")
            .isGreaterThan(100_000);
    }

    @Test
    void matchingTimeVsRuleCount_flat() {
        double rate100;
        double rate10000;

        {
            var matcher = EventMatcher.create();
            for (int i = 0; i < 100; i++) {
                matcher.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
            }
            Map<String, Object> event = Map.of("id", "id-50");
            for (int i = 0; i < 10_000; i++) matcher.match(event);
            long start = System.nanoTime();
            for (int i = 0; i < 50_000; i++) matcher.match(event);
            rate100 = 50_000.0 / ((System.nanoTime() - start) / 1_000_000_000.0);
        }

        {
            var matcher = EventMatcher.create();
            for (int i = 0; i < 10_000; i++) {
                matcher.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
            }
            Map<String, Object> event = Map.of("id", "id-5000");
            for (int i = 0; i < 10_000; i++) matcher.match(event);
            long start = System.nanoTime();
            for (int i = 0; i < 50_000; i++) matcher.match(event);
            rate10000 = 50_000.0 / ((System.nanoTime() - start) / 1_000_000_000.0);
        }

        System.out.printf("100 rules: %.0f events/sec%n", rate100);
        System.out.printf("10000 rules: %.0f events/sec%n", rate10000);

        double ratio = rate100 / rate10000;
        System.out.printf("Ratio (100/10000): %.2f (should be near 1.0 for O(value-length))%n", ratio);
        assertThat(ratio).as("100 vs 10000 rules — trie gives O(value-length), ratio should be <3x")
            .isLessThan(3.0);
    }
}
