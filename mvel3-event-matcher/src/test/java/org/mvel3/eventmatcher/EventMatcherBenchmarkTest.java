package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;
import software.amazon.event.ruler.Machine;

import static org.assertj.core.api.Assertions.assertThat;

class EventMatcherBenchmarkTest {

    private static final int WARMUP = 10_000;
    private static final int ITERATIONS = 100_000;

    @Test
    void headToHead_exactMatch_100rules_jsonInput() throws Exception {
        int ruleCount = 100;
        int targetRule = 50;
        String jsonEvent = "{\"source\": \"source-" + targetRule + "\"}";

        var mvelMatcher = EventMatcher.create();
        var awsMachine = new Machine();

        for (int i = 0; i < ruleCount; i++) {
            mvelMatcher.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            awsMachine.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
        }

        assertThat(mvelMatcher.match(jsonEvent)).containsExactly("rule-" + targetRule);
        assertThat(awsMachine.rulesForJSONEvent(jsonEvent)).containsExactly("rule-" + targetRule);

        for (int i = 0; i < WARMUP; i++) mvelMatcher.match(jsonEvent);
        long mvelStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) mvelMatcher.match(jsonEvent);
        long mvelElapsed = System.nanoTime() - mvelStart;

        for (int i = 0; i < WARMUP; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsElapsed = System.nanoTime() - awsStart;

        double mvelRate = (double) ITERATIONS / (mvelElapsed / 1_000_000_000.0);
        double awsRate = (double) ITERATIONS / (awsElapsed / 1_000_000_000.0);
        double ratio = mvelRate / awsRate;

        System.out.printf("=== Head-to-head: Exact match, %d rules, JSON input ===%n", ruleCount);
        System.out.printf("  MVEL EventMatcher: %,.0f events/sec%n", mvelRate);
        System.out.printf("  AWS Event Ruler:   %,.0f events/sec%n", awsRate);
        System.out.printf("  Ratio (MVEL/AWS):  %.2fx%n", ratio);
    }

    @Test
    void headToHead_exactMatch_1000rules_jsonInput() throws Exception {
        int ruleCount = 1000;
        int targetRule = 500;
        String jsonEvent = "{\"source\": \"source-" + targetRule + "\"}";

        var mvelMatcher = EventMatcher.create();
        var awsMachine = new Machine();

        for (int i = 0; i < ruleCount; i++) {
            mvelMatcher.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            awsMachine.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
        }

        assertThat(mvelMatcher.match(jsonEvent)).containsExactly("rule-" + targetRule);
        assertThat(awsMachine.rulesForJSONEvent(jsonEvent)).containsExactly("rule-" + targetRule);

        for (int i = 0; i < WARMUP; i++) mvelMatcher.match(jsonEvent);
        long mvelStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) mvelMatcher.match(jsonEvent);
        long mvelElapsed = System.nanoTime() - mvelStart;

        for (int i = 0; i < WARMUP; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsElapsed = System.nanoTime() - awsStart;

        double mvelRate = (double) ITERATIONS / (mvelElapsed / 1_000_000_000.0);
        double awsRate = (double) ITERATIONS / (awsElapsed / 1_000_000_000.0);
        double ratio = mvelRate / awsRate;

        System.out.printf("=== Head-to-head: Exact match, %d rules, JSON input ===%n", ruleCount);
        System.out.printf("  MVEL EventMatcher: %,.0f events/sec%n", mvelRate);
        System.out.printf("  AWS Event Ruler:   %,.0f events/sec%n", awsRate);
        System.out.printf("  Ratio (MVEL/AWS):  %.2fx%n", ratio);
    }

    @Test
    void headToHead_multiField_jsonInput() throws Exception {
        int ruleCount = 100;
        String jsonEvent = "{\"source\": \"aws.ec2\", \"detail\": {\"state\": \"running\", \"region\": \"us-east-1\"}}";

        var mvelMatcher = EventMatcher.create();
        var awsMachine = new Machine();

        for (int i = 0; i < ruleCount; i++) {
            String src = "source-" + i;
            mvelMatcher.addRule("rule-" + i, "{ source: \"" + src + "\", detail.state: \"running\" }");
            awsMachine.addRule("rule-" + i, "{\"source\": [\"" + src + "\"], \"detail\": {\"state\": [\"running\"]}}");
        }
        mvelMatcher.addRule("target", "{ source: \"aws.ec2\", detail.state: \"running\" }");
        awsMachine.addRule("target", "{\"source\": [\"aws.ec2\"], \"detail\": {\"state\": [\"running\"]}}");

        assertThat(mvelMatcher.match(jsonEvent)).containsExactly("target");
        assertThat(awsMachine.rulesForJSONEvent(jsonEvent)).containsExactly("target");

        for (int i = 0; i < WARMUP; i++) mvelMatcher.match(jsonEvent);
        long mvelStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) mvelMatcher.match(jsonEvent);
        long mvelElapsed = System.nanoTime() - mvelStart;

        for (int i = 0; i < WARMUP; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsStart = System.nanoTime();
        for (int i = 0; i < ITERATIONS; i++) awsMachine.rulesForJSONEvent(jsonEvent);
        long awsElapsed = System.nanoTime() - awsStart;

        double mvelRate = (double) ITERATIONS / (mvelElapsed / 1_000_000_000.0);
        double awsRate = (double) ITERATIONS / (awsElapsed / 1_000_000_000.0);
        double ratio = mvelRate / awsRate;

        System.out.printf("=== Head-to-head: Multi-field, %d rules, JSON input ===%n", ruleCount + 1);
        System.out.printf("  MVEL EventMatcher: %,.0f events/sec%n", mvelRate);
        System.out.printf("  AWS Event Ruler:   %,.0f events/sec%n", awsRate);
        System.out.printf("  Ratio (MVEL/AWS):  %.2fx%n", ratio);
    }

    @Test
    void scalingTest_bothEngines_ruleCountIndependence() throws Exception {
        System.out.printf("=== Scaling test: 100 vs 10,000 rules ===%n");

        for (int ruleCount : new int[]{100, 10_000}) {
            String jsonEvent = "{\"id\": \"id-" + (ruleCount / 2) + "\"}";

            var mvelMatcher = EventMatcher.create();
            var awsMachine = new Machine();
            for (int i = 0; i < ruleCount; i++) {
                mvelMatcher.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
                awsMachine.addRule("rule-" + i, "{\"id\": [\"id-" + i + "\"]}");
            }

            for (int i = 0; i < WARMUP; i++) mvelMatcher.match(jsonEvent);
            long mvelStart = System.nanoTime();
            for (int i = 0; i < 50_000; i++) mvelMatcher.match(jsonEvent);
            double mvelRate = 50_000.0 / ((System.nanoTime() - mvelStart) / 1_000_000_000.0);

            for (int i = 0; i < WARMUP; i++) awsMachine.rulesForJSONEvent(jsonEvent);
            long awsStart = System.nanoTime();
            for (int i = 0; i < 50_000; i++) awsMachine.rulesForJSONEvent(jsonEvent);
            double awsRate = 50_000.0 / ((System.nanoTime() - awsStart) / 1_000_000_000.0);

            System.out.printf("  %,6d rules — MVEL: %,.0f  AWS: %,.0f  ratio: %.2fx%n",
                ruleCount, mvelRate, awsRate, mvelRate / awsRate);
        }
    }
}
