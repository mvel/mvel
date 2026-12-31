package org.mvel3.eventmatcher;

import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import software.amazon.event.ruler.Machine;

import java.util.Set;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 2)
@Fork(0)
public class EventMatcherBenchmark {

    // ── Exact Match (covers single-rule baseline + scaling) ──────────────

    @State(Scope.Thread)
    public static class ExactMatchState {
        @Param({"1", "100", "1000", "10000"})
        int ruleCount;

        EventMatcher<String> mvel;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            mvel = EventMatcher.create();
            ruler = new Machine();
            int target = ruleCount / 2;
            json = "{\"source\": \"source-" + target + "\"}";
            for (int i = 0; i < ruleCount; i++) {
                mvel.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
                ruler.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
            }
        }
    }

    @Benchmark
    public Set<String> exactMatch_mvel(ExactMatchState s) {
        return s.mvel.match(s.json);
    }

    @Benchmark
    public Object exactMatch_ruler(ExactMatchState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── High Match Ratio (95 of 100 rules match) ────────────────────────

    @State(Scope.Thread)
    public static class HighMatchRatioState {
        EventMatcher<String> mvel;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            mvel = EventMatcher.create();
            ruler = new Machine();
            for (int i = 0; i < 95; i++) {
                mvel.addRule("broad-" + i, "{ type: \"alert\" }");
                ruler.addRule("broad-" + i, "{\"type\": [\"alert\"]}");
            }
            for (int i = 0; i < 5; i++) {
                mvel.addRule("narrow-" + i, "{ type: \"rare-" + i + "\" }");
                ruler.addRule("narrow-" + i, "{\"type\": [\"rare-" + i + "\"]}");
            }
            json = "{\"type\": \"alert\", \"severity\": \"high\"}";
        }
    }

    @Benchmark
    public Set<String> highMatchRatio_mvel(HighMatchRatioState s) {
        return s.mvel.match(s.json);
    }

    @Benchmark
    public Object highMatchRatio_ruler(HighMatchRatioState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Many Fields (15-field event, rules reference 2 fields) ──────────

    @State(Scope.Thread)
    public static class ManyFieldsState {
        EventMatcher<String> mvel;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            mvel = EventMatcher.create();
            ruler = new Machine();

            StringBuilder sb = new StringBuilder("{");
            for (int f = 0; f < 15; f++) {
                if (f > 0) sb.append(", ");
                sb.append("\"f").append(f).append("\": \"v").append(f).append("\"");
            }
            sb.append("}");
            json = sb.toString();

            for (int i = 0; i < 100; i++) {
                mvel.addRule("rule-" + i,
                        "{ f3: \"v3\", f12: \"val-" + i + "\" }");
                ruler.addRule("rule-" + i,
                        "{\"f3\": [\"v3\"], \"f12\": [\"val-" + i + "\"]}");
            }
            mvel.addRule("target", "{ f3: \"v3\", f12: \"v12\" }");
            ruler.addRule("target", "{\"f3\": [\"v3\"], \"f12\": [\"v12\"]}");
        }
    }

    @Benchmark
    public Set<String> manyFields_mvel(ManyFieldsState s) {
        return s.mvel.match(s.json);
    }

    @Benchmark
    public Object manyFields_ruler(ManyFieldsState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Mixed Predicates (exact + prefix + expression + regex) ───────────
    // No Event Ruler equivalent — expression and regex are MVEL-only.

    @State(Scope.Thread)
    public static class MixedPredicatesState {
        EventMatcher<String> mvel;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            mvel = EventMatcher.create();
            for (int i = 0; i < 25; i++) {
                mvel.addRule("exact-" + i, "{ source: \"src-" + i + "\" }");
            }
            for (int i = 0; i < 25; i++) {
                mvel.addRule("prefix-" + i, "{ source: prefix(\"pfx-" + i + "\") }");
            }
            for (int i = 0; i < 25; i++) {
                mvel.addRule("expr-" + i, "{ count: value > " + (i * 10) + " }");
            }
            for (int i = 0; i < 25; i++) {
                mvel.addRule("regex-" + i, "{ id: matches(\"id-" + i + "-[a-f0-9]+\") }");
            }
            json = "{\"source\": \"src-12\", \"count\": 500, \"id\": \"id-7-deadbeef\"}";
        }
    }

    @Benchmark
    public Set<String> mixedPredicates_mvel(MixedPredicatesState s) {
        return s.mvel.match(s.json);
    }

    // ── Large Values (200-char field values) ─────────────────────────────

    @State(Scope.Thread)
    public static class LargeValuesState {
        EventMatcher<String> mvel;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            mvel = EventMatcher.create();
            ruler = new Machine();

            String baseUrl = "https://api.example.com/v2/resources/";
            String targetSuffix = "a".repeat(160);
            String targetValue = baseUrl + targetSuffix;
            json = "{\"url\": \"" + targetValue + "\"}";

            for (int i = 0; i < 100; i++) {
                String suffix = String.valueOf((char) ('a' + (i % 26))).repeat(160);
                String val = baseUrl + i + "/" + suffix;
                mvel.addRule("rule-" + i, "{ url: \"" + val + "\" }");
                ruler.addRule("rule-" + i, "{\"url\": [\"" + val + "\"]}");
            }
            mvel.addRule("target", "{ url: \"" + targetValue + "\" }");
            ruler.addRule("target", "{\"url\": [\"" + targetValue + "\"]}");
        }
    }

    @Benchmark
    public Set<String> largeValues_mvel(LargeValuesState s) {
        return s.mvel.match(s.json);
    }

    @Benchmark
    public Object largeValues_ruler(LargeValuesState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Rule Churn (add rule + match, triggers orderedFields recompute) ──
    // No Event Ruler equivalent — tests MVEL-specific recomputation cost.

    @State(Scope.Thread)
    public static class RuleChurnState {
        EventMatcher<String> mvel;
        String json;
        int counter;

        @Setup(Level.Iteration)
        public void setup() {
            mvel = EventMatcher.create();
            json = "{\"source\": \"target\"}";
            for (int i = 0; i < 100; i++) {
                mvel.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            }
            mvel.addRule("target", "{ source: \"target\" }");
            mvel.match(json);
            counter = 0;
        }
    }

    @Benchmark
    public Set<String> ruleChurn_addAndMatch(RuleChurnState s) {
        s.mvel.addRule("churn-" + s.counter++, "{ source: \"churn-" + s.counter + "\" }");
        return s.mvel.match(s.json);
    }

    // ── Multi-field (existing scenario, now with JMH) ────────────────────

    @State(Scope.Thread)
    public static class MultiFieldState {
        EventMatcher<String> mvel;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            mvel = EventMatcher.create();
            ruler = new Machine();
            json = "{\"source\": \"aws.ec2\", \"detail\": {\"state\": \"running\", \"region\": \"us-east-1\"}}";

            for (int i = 0; i < 100; i++) {
                String src = "source-" + i;
                mvel.addRule("rule-" + i, "{ source: \"" + src + "\", detail.state: \"running\" }");
                ruler.addRule("rule-" + i, "{\"source\": [\"" + src + "\"], \"detail\": {\"state\": [\"running\"]}}");
            }
            mvel.addRule("target", "{ source: \"aws.ec2\", detail.state: \"running\" }");
            ruler.addRule("target", "{\"source\": [\"aws.ec2\"], \"detail\": {\"state\": [\"running\"]}}");
        }
    }

    @Benchmark
    public Set<String> multiField_mvel(MultiFieldState s) {
        return s.mvel.match(s.json);
    }

    @Benchmark
    public Object multiField_ruler(MultiFieldState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Runner ───────────────────────────────────────────────────────────

    public static void main(String[] args) throws Exception {
        Options opt = new OptionsBuilder()
                .include(EventMatcherBenchmark.class.getSimpleName())

                .build();
        new Runner(opt).run();
    }
}
