package org.mvel3.eventmatcher;

import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.transpiler.context.Declaration;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import software.amazon.event.ruler.Machine;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 2)
// @Fork(0): exec:java cannot set classpath for forked VMs. See BENCHMARKS.md.
@Fork(value = 0)
public class EventMatcherBenchmark {

    // ── Exact Match (covers single-rule baseline + scaling) ──────────────

    @State(Scope.Thread)
    public static class ExactMatchState {
        @Param({"1", "100", "1000", "10000"})
        int ruleCount;

        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();
            int target = ruleCount / 2;
            json = "{\"source\": \"source-" + target + "\"}";
            for (int i = 0; i < ruleCount; i++) {
                tree.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
                streaming.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
                ruler.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
            }
        }
    }

    @Benchmark
    public Set<String> exactMatch_tree(ExactMatchState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> exactMatch_streaming(ExactMatchState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object exactMatch_ruler(ExactMatchState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── High Match Ratio (95 of 100 rules match) ────────────────────────

    @State(Scope.Thread)
    public static class HighMatchRatioState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();
            for (int i = 0; i < 95; i++) {
                tree.addRule("broad-" + i, "{ type: \"alert\" }");
                streaming.addRule("broad-" + i, "{ type: \"alert\" }");
                ruler.addRule("broad-" + i, "{\"type\": [\"alert\"]}");
            }
            for (int i = 0; i < 5; i++) {
                tree.addRule("narrow-" + i, "{ type: \"rare-" + i + "\" }");
                streaming.addRule("narrow-" + i, "{ type: \"rare-" + i + "\" }");
                ruler.addRule("narrow-" + i, "{\"type\": [\"rare-" + i + "\"]}");
            }
            json = "{\"type\": \"alert\", \"severity\": \"high\"}";
        }
    }

    @Benchmark
    public Set<String> highMatchRatio_tree(HighMatchRatioState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> highMatchRatio_streaming(HighMatchRatioState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object highMatchRatio_ruler(HighMatchRatioState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Many Fields (15-field event, rules reference 2 fields) ──────────

    @State(Scope.Thread)
    public static class ManyFieldsState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();

            StringBuilder sb = new StringBuilder("{");
            for (int f = 0; f < 15; f++) {
                if (f > 0) sb.append(", ");
                sb.append("\"f").append(f).append("\": \"v").append(f).append("\"");
            }
            sb.append("}");
            json = sb.toString();

            for (int i = 0; i < 100; i++) {
                tree.addRule("rule-" + i, "{ f3: \"v3\", f12: \"val-" + i + "\" }");
                streaming.addRule("rule-" + i, "{ f3: \"v3\", f12: \"val-" + i + "\" }");
                ruler.addRule("rule-" + i, "{\"f3\": [\"v3\"], \"f12\": [\"val-" + i + "\"]}");
            }
            tree.addRule("target", "{ f3: \"v3\", f12: \"v12\" }");
            streaming.addRule("target", "{ f3: \"v3\", f12: \"v12\" }");
            ruler.addRule("target", "{\"f3\": [\"v3\"], \"f12\": [\"v12\"]}");
        }
    }

    @Benchmark
    public Set<String> manyFields_tree(ManyFieldsState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> manyFields_streaming(ManyFieldsState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object manyFields_ruler(ManyFieldsState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Mixed Predicates (exact + prefix + expression + regex) ───────────

    @State(Scope.Thread)
    public static class MixedPredicatesState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 25; i++) {
                tree.addRule("exact-" + i, "{ source: \"src-" + i + "\" }");
                streaming.addRule("exact-" + i, "{ source: \"src-" + i + "\" }");
            }
            for (int i = 0; i < 25; i++) {
                tree.addRule("prefix-" + i, "{ source: prefix(\"pfx-" + i + "\") }");
                streaming.addRule("prefix-" + i, "{ source: prefix(\"pfx-" + i + "\") }");
            }
            for (int i = 0; i < 25; i++) {
                tree.addRule("expr-" + i, "{ count: value > " + (i * 10) + " }");
                streaming.addRule("expr-" + i, "{ count: value > " + (i * 10) + " }");
            }
            for (int i = 0; i < 25; i++) {
                tree.addRule("regex-" + i, "{ id: matches(\"id-" + i + "-[a-f0-9]+\") }");
                streaming.addRule("regex-" + i, "{ id: matches(\"id-" + i + "-[a-f0-9]+\") }");
            }
            json = "{\"source\": \"src-12\", \"count\": 500, \"id\": \"id-7-deadbeef\"}";
        }
    }

    @Benchmark
    public Set<String> mixedPredicates_tree(MixedPredicatesState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> mixedPredicates_streaming(MixedPredicatesState s) {
        return s.streaming.match(s.json);
    }

    // ── Large Values (200-char field values) ─────────────────────────────

    @State(Scope.Thread)
    public static class LargeValuesState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();

            String baseUrl = "https://api.example.com/v2/resources/";
            String targetSuffix = "a".repeat(160);
            String targetValue = baseUrl + targetSuffix;
            json = "{\"url\": \"" + targetValue + "\"}";

            for (int i = 0; i < 100; i++) {
                String suffix = String.valueOf((char) ('a' + (i % 26))).repeat(160);
                String val = baseUrl + i + "/" + suffix;
                tree.addRule("rule-" + i, "{ url: \"" + val + "\" }");
                streaming.addRule("rule-" + i, "{ url: \"" + val + "\" }");
                ruler.addRule("rule-" + i, "{\"url\": [\"" + val + "\"]}");
            }
            tree.addRule("target", "{ url: \"" + targetValue + "\" }");
            streaming.addRule("target", "{ url: \"" + targetValue + "\" }");
            ruler.addRule("target", "{\"url\": [\"" + targetValue + "\"]}");
        }
    }

    @Benchmark
    public Set<String> largeValues_tree(LargeValuesState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> largeValues_streaming(LargeValuesState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object largeValues_ruler(LargeValuesState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Rule Churn (add rule + match, triggers orderedFields recompute) ──

    @State(Scope.Thread)
    public static class RuleChurnState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;
        int treeCounter;
        int streamingCounter;

        @Setup(Level.Iteration)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            json = "{\"source\": \"target\"}";
            for (int i = 0; i < 100; i++) {
                tree.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
                streaming.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            }
            tree.addRule("target", "{ source: \"target\" }");
            streaming.addRule("target", "{ source: \"target\" }");
            tree.match(json);
            streaming.match(json);
            treeCounter = 0;
            streamingCounter = 0;
        }
    }

    @Benchmark
    public Set<String> ruleChurn_tree(RuleChurnState s) {
        s.tree.addRule("churn-" + s.treeCounter++, "{ source: \"churn-" + s.treeCounter + "\" }");
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> ruleChurn_streaming(RuleChurnState s) {
        s.streaming.addRule("churn-" + s.streamingCounter++, "{ source: \"churn-" + s.streamingCounter + "\" }");
        return s.streaming.match(s.json);
    }

    // ── Multi-field (existing scenario, now with JMH) ────────────────────

    @State(Scope.Thread)
    public static class MultiFieldState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();
            json = "{\"source\": \"aws.ec2\", \"detail\": {\"state\": \"running\", \"region\": \"us-east-1\"}}";

            for (int i = 0; i < 100; i++) {
                String src = "source-" + i;
                tree.addRule("rule-" + i, "{ source: \"" + src + "\", detail.state: \"running\" }");
                streaming.addRule("rule-" + i, "{ source: \"" + src + "\", detail.state: \"running\" }");
                ruler.addRule("rule-" + i, "{\"source\": [\"" + src + "\"], \"detail\": {\"state\": [\"running\"]}}");
            }
            tree.addRule("target", "{ source: \"aws.ec2\", detail.state: \"running\" }");
            streaming.addRule("target", "{ source: \"aws.ec2\", detail.state: \"running\" }");
            ruler.addRule("target", "{\"source\": [\"aws.ec2\"], \"detail\": {\"state\": [\"running\"]}}");
        }
    }

    @Benchmark
    public Set<String> multiField_tree(MultiFieldState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> multiField_streaming(MultiFieldState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object multiField_ruler(MultiFieldState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Alternation / EXACT_OR (MVEL-only) ──────────────────────────────

    @State(Scope.Thread)
    public static class ExactOrState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 100; i++) {
                tree.addRule("rule-" + i, "{ status: \"active\" | \"pending\" | \"review\" | \"draft\" | \"val-" + i + "\" }");
                streaming.addRule("rule-" + i, "{ status: \"active\" | \"pending\" | \"review\" | \"draft\" | \"val-" + i + "\" }");
            }
            json = "{\"status\": \"val-50\"}";
        }
    }

    @Benchmark
    public Set<String> exactOr_tree(ExactOrState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> exactOr_streaming(ExactOrState s) {
        return s.streaming.match(s.json);
    }

    // ── Isolated Prefix (with Event Ruler comparison) ───────────────────

    @State(Scope.Thread)
    public static class PrefixState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();
            for (int i = 0; i < 100; i++) {
                String padded = String.format("%03d", i);
                tree.addRule("rule-" + i, "{ source: prefix(\"aws.service-" + padded + ".\") }");
                streaming.addRule("rule-" + i, "{ source: prefix(\"aws.service-" + padded + ".\") }");
                ruler.addRule("rule-" + i, "{\"source\": [{\"prefix\": \"aws.service-" + padded + ".\"}]}");
            }
            json = "{\"source\": \"aws.service-042.us-east-1\"}";
        }
    }

    @Benchmark
    public Set<String> prefix_tree(PrefixState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> prefix_streaming(PrefixState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object prefix_ruler(PrefixState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── Isolated Regex (MVEL-only) ──────────────────────────────────────

    @State(Scope.Thread)
    public static class RegexState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 100; i++) {
                tree.addRule("rule-" + i, "{ id: matches(\"evt-" + i + "-[a-f0-9]{8}\") }");
                streaming.addRule("rule-" + i, "{ id: matches(\"evt-" + i + "-[a-f0-9]{8}\") }");
            }
            json = "{\"id\": \"evt-42-deadbeef\"}";
        }
    }

    @Benchmark
    public Set<String> regex_tree(RegexState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> regex_streaming(RegexState s) {
        return s.streaming.match(s.json);
    }

    // ── Isolated Expression (MVEL-only) ─────────────────────────────────

    @State(Scope.Thread)
    public static class ExpressionState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 100; i++) {
                int low = i * 10;
                int high = low + 9;
                tree.addRule("range-" + i, "{ temp: value >= " + low + " && value <= " + high + " }");
                streaming.addRule("range-" + i, "{ temp: value >= " + low + " && value <= " + high + " }");
            }
            json = "{\"temp\": 425}";
        }
    }

    @Benchmark
    public Set<String> expression_tree(ExpressionState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> expression_streaming(ExpressionState s) {
        return s.streaming.match(s.json);
    }

    // ── Where Clause (tests flat-only fast path toggle) ─────────────────

    @State(Scope.Thread)
    public static class WhereClauseState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 100; i++) {
                tree.addRule("guarded-" + i, "{ type: \"alert\" } where severity == \"critical\"");
                streaming.addRule("guarded-" + i, "{ type: \"alert\" } where severity == \"critical\"");
            }
            for (int i = 0; i < 100; i++) {
                tree.addRule("plain-" + i, "{ type: \"alert\" }");
                streaming.addRule("plain-" + i, "{ type: \"alert\" }");
            }
            json = "{\"type\": \"alert\", \"severity\": \"critical\"}";
        }
    }

    @Benchmark
    public Set<String> whereClause_tree(WhereClauseState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> whereClause_streaming(WhereClauseState s) {
        return s.streaming.match(s.json);
    }

    // ── Shared-Prefix Radix Trie Stress (MVEL-only) ─────────────────────

    @State(Scope.Thread)
    public static class SharedPrefixState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            String base = "https://api.example.com/v2/resources/tenant-";
            for (int i = 0; i < 1000; i++) {
                String padded = String.format("%04d", i);
                tree.addRule("rule-" + i, "{ url: \"" + base + padded + "/data\" }");
                streaming.addRule("rule-" + i, "{ url: \"" + base + padded + "/data\" }");
            }
            json = "{\"url\": \"" + base + "0500/data\"}";
        }
    }

    @Benchmark
    public Set<String> sharedPrefix_tree(SharedPrefixState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> sharedPrefix_streaming(SharedPrefixState s) {
        return s.streaming.match(s.json);
    }

    // ── Adversarial Selectivity (selective field registered last) ────────

    @State(Scope.Thread)
    public static class AdversarialSelectivityState {
        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        String json;

        @Setup(Level.Trial)
        public void setup() {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            for (int i = 0; i < 100; i++) {
                tree.addRule("rule-" + i,
                    "{ f0: \"common\", f1: \"common\", f2: \"common\", f3: \"common\", " +
                    "f4: \"common\", f5: \"common\", f6: \"common\", f7: \"common\", " +
                    "f8: \"unique-" + i + "\" }");
                streaming.addRule("rule-" + i,
                    "{ f0: \"common\", f1: \"common\", f2: \"common\", f3: \"common\", " +
                    "f4: \"common\", f5: \"common\", f6: \"common\", f7: \"common\", " +
                    "f8: \"unique-" + i + "\" }");
            }
            json = "{\"f0\":\"common\",\"f1\":\"common\",\"f2\":\"common\",\"f3\":\"common\"," +
                   "\"f4\":\"common\",\"f5\":\"common\",\"f6\":\"common\",\"f7\":\"common\"," +
                   "\"f8\":\"unique-42\"}";
        }
    }

    @Benchmark
    public Set<String> adversarialSelectivity_tree(AdversarialSelectivityState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> adversarialSelectivity_streaming(AdversarialSelectivityState s) {
        return s.streaming.match(s.json);
    }

    // ── High Rule Count (BitSet scaling) ────────────────────────────────

    @State(Scope.Thread)
    public static class HighRuleCountState {
        @Param({"10000", "50000"})
        int ruleCount;

        EventMatcher<String> tree;
        EventMatcher<String> streaming;
        Machine ruler;
        String json;

        @Setup(Level.Trial)
        public void setup() throws Exception {
            tree = EventMatcher.create();
            streaming = EventMatcher.create(new StreamingEventParser());
            ruler = new Machine();
            int target = ruleCount / 2;
            json = "{\"id\": \"id-" + target + "\"}";
            for (int i = 0; i < ruleCount; i++) {
                tree.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
                streaming.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
                ruler.addRule("rule-" + i, "{\"id\": [\"id-" + i + "\"]}");
            }
        }
    }

    @Benchmark
    public Set<String> highRuleCount_tree(HighRuleCountState s) {
        return s.tree.match(s.json);
    }

    @Benchmark
    public Set<String> highRuleCount_streaming(HighRuleCountState s) {
        return s.streaming.match(s.json);
    }

    @Benchmark
    public Object highRuleCount_ruler(HighRuleCountState s) throws Exception {
        return s.ruler.rulesForJSONEvent(s.json);
    }

    // ── MVEL Language-Level (compiled match() expression vs API) ─────────
    //
    // Both paths use 1 rule and Map<String,Object> input.  The ONLY
    // difference is the call overhead: _api calls EventMatcher.match(Map)
    // directly; _mvel goes through the compiled evaluator →
    // MatchExpressionSupport.matches() → EventMatcher.match(Map).
    // Any measurable throughput gap is overhead to eliminate.

    @State(Scope.Thread)
    public static class MvelLanguageLevelState {
        EventMatcher<String> apiMatcher;
        Map<String, Object> event;
        @SuppressWarnings("rawtypes")
        Evaluator mvelExpr;
        Map<String, Object> mvelContext;

        @SuppressWarnings("unchecked")
        @Setup(Level.Trial)
        public void setup() {
            apiMatcher = EventMatcher.create();
            apiMatcher.addRule("_", "{ source: \"source-50\" }");
            event = Map.of("source", "source-50");

            mvelExpr = MVEL.map(Declaration.of("event", Object.class))
                .out(Object.class)
                .expression("match(event) { { source: \"source-50\" } }")
                .compile(org.mvel3.Mode.COMPILED);
            mvelContext = Map.of("event", event);
        }
    }

    @Benchmark
    public Set<String> exactMatch_api(MvelLanguageLevelState s) {
        return s.apiMatcher.match(s.event);
    }

    @Benchmark
    public Object exactMatch_mvel(MvelLanguageLevelState s) {
        return s.mvelExpr.eval(s.mvelContext);
    }

    // ── Runner ───────────────────────────────────────────────────────────

    public static void main(String[] args) throws Exception {
        System.out.println("MVEL version: " + MVEL.class.getPackage().getImplementationVersion());
        System.out.println("Event Ruler version: " + Machine.class.getPackage().getImplementationVersion());
        Options opt = new OptionsBuilder()
                .include(EventMatcherBenchmark.class.getSimpleName())
                .build();
        new Runner(opt).run();
    }
}
