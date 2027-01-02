package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;
import software.amazon.event.ruler.Machine;

import static org.assertj.core.api.Assertions.assertThat;

class EventMatcherBenchmarkTest {

    // ── Exact match ─────────────────────────────────────────────────────

    @Test
    void exactMatch_singleRule() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        mvel.addRule("rule-0", "{ source: \"source-0\" }");
        ruler.addRule("rule-0", "{\"source\": [\"source-0\"]}");

        String json = "{\"source\": \"source-0\"}";
        assertThat(mvel.match(json)).containsExactly("rule-0");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("rule-0");
    }

    @Test
    void exactMatch_100rules() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            ruler.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
        }

        String json = "{\"source\": \"source-50\"}";
        assertThat(mvel.match(json)).containsExactly("rule-50");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("rule-50");
    }

    @Test
    void exactMatch_1000rules() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        for (int i = 0; i < 1000; i++) {
            mvel.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
            ruler.addRule("rule-" + i, "{\"source\": [\"source-" + i + "\"]}");
        }

        String json = "{\"source\": \"source-500\"}";
        assertThat(mvel.match(json)).containsExactly("rule-500");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("rule-500");
    }

    // ── High match ratio ────────────────────────────────────────────────

    @Test
    void highMatchRatio_95of100match() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        for (int i = 0; i < 95; i++) {
            mvel.addRule("broad-" + i, "{ type: \"alert\" }");
            ruler.addRule("broad-" + i, "{\"type\": [\"alert\"]}");
        }
        for (int i = 0; i < 5; i++) {
            mvel.addRule("narrow-" + i, "{ type: \"rare-" + i + "\" }");
            ruler.addRule("narrow-" + i, "{\"type\": [\"rare-" + i + "\"]}");
        }

        String json = "{\"type\": \"alert\", \"severity\": \"high\"}";
        assertThat(mvel.match(json)).hasSize(95);
        assertThat(ruler.rulesForJSONEvent(json)).hasSize(95);
    }

    // ── Many fields ─────────────────────────────────────────────────────

    @Test
    void manyFields_15fieldEvent_rulesOn2fields() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();

        StringBuilder sb = new StringBuilder("{");
        for (int f = 0; f < 15; f++) {
            if (f > 0) sb.append(", ");
            sb.append("\"f").append(f).append("\": \"v").append(f).append("\"");
        }
        sb.append("}");
        String json = sb.toString();

        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i, "{ f3: \"v3\", f12: \"val-" + i + "\" }");
            ruler.addRule("rule-" + i, "{\"f3\": [\"v3\"], \"f12\": [\"val-" + i + "\"]}");
        }
        mvel.addRule("target", "{ f3: \"v3\", f12: \"v12\" }");
        ruler.addRule("target", "{\"f3\": [\"v3\"], \"f12\": [\"v12\"]}");

        assertThat(mvel.match(json)).containsExactly("target");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("target");
    }

    // ── Mixed predicates (MVEL-only) ────────────────────────────────────

    @Test
    void mixedPredicates_exactPrefixExpressionRegex() {
        var mvel = EventMatcher.create();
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

        String json = "{\"source\": \"src-12\", \"count\": 500, \"id\": \"id-7-deadbeef\"}";
        var result = mvel.match(json);

        assertThat(result).contains("exact-12");
        assertThat(result).contains("regex-7");
        assertThat(result.stream().filter(r -> r.startsWith("expr-"))).isNotEmpty();
    }

    // ── Large values ────────────────────────────────────────────────────

    @Test
    void largeValues_200charStrings() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();

        String baseUrl = "https://api.example.com/v2/resources/";
        String targetSuffix = "a".repeat(160);
        String targetValue = baseUrl + targetSuffix;
        String json = "{\"url\": \"" + targetValue + "\"}";

        for (int i = 0; i < 100; i++) {
            String suffix = String.valueOf((char) ('a' + (i % 26))).repeat(160);
            String val = baseUrl + i + "/" + suffix;
            mvel.addRule("rule-" + i, "{ url: \"" + val + "\" }");
            ruler.addRule("rule-" + i, "{\"url\": [\"" + val + "\"]}");
        }
        mvel.addRule("target", "{ url: \"" + targetValue + "\" }");
        ruler.addRule("target", "{\"url\": [\"" + targetValue + "\"]}");

        assertThat(mvel.match(json)).containsExactly("target");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("target");
    }

    // ── Rule churn (MVEL-only) ──────────────────────────────────────────

    @Test
    void ruleChurn_addRuleThenMatch() {
        var mvel = EventMatcher.create();
        String json = "{\"source\": \"target\"}";
        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i, "{ source: \"source-" + i + "\" }");
        }
        mvel.addRule("target", "{ source: \"target\" }");
        assertThat(mvel.match(json)).containsExactly("target");

        mvel.addRule("churn-0", "{ source: \"churn-0\" }");
        assertThat(mvel.match(json)).containsExactly("target");

        mvel.addRule("churn-1", "{ source: \"target\" }");
        assertThat(mvel.match(json)).containsExactlyInAnyOrder("target", "churn-1");
    }

    // ── Alternation (EXACT_OR) ─────────────────────────────────────────

    @Test
    void exactOr_alternationValues() {
        var mvel = EventMatcher.create();
        mvel.addRule("status-match", "{ status: \"active\" | \"pending\" | \"review\" }");
        mvel.addRule("status-closed", "{ status: \"closed\" }");

        assertThat(mvel.match("{\"status\": \"pending\"}")).containsExactly("status-match");
        assertThat(mvel.match("{\"status\": \"closed\"}")).containsExactly("status-closed");
        assertThat(mvel.match("{\"status\": \"archived\"}")).isEmpty();
    }

    // ── Isolated prefix (with Event Ruler comparison) ───────────────────

    @Test
    void prefix_isolatedScenario() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        for (int i = 0; i < 100; i++) {
            String padded = String.format("%03d", i);
            mvel.addRule("rule-" + i, "{ source: prefix(\"aws.service-" + padded + ".\") }");
            ruler.addRule("rule-" + i, "{\"source\": [{\"prefix\": \"aws.service-" + padded + ".\"}]}");
        }

        String json = "{\"source\": \"aws.service-042.us-east-1\"}";
        assertThat(mvel.match(json)).containsExactly("rule-42");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("rule-42");
    }

    // ── Isolated regex (MVEL-only) ──────────────────────────────────────

    @Test
    void regex_isolatedScenario() {
        var mvel = EventMatcher.create();
        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i, "{ id: matches(\"evt-" + i + "-[a-f0-9]{8}\") }");
        }

        assertThat(mvel.match("{\"id\": \"evt-42-deadbeef\"}")).containsExactly("rule-42");
        assertThat(mvel.match("{\"id\": \"evt-42-not-hex!\"}")).isEmpty();
    }

    // ── Isolated expression (MVEL-only) ─────────────────────────────────

    @Test
    void expression_isolatedScenario() {
        var mvel = EventMatcher.create();
        for (int i = 0; i < 100; i++) {
            int low = i * 10;
            int high = low + 9;
            mvel.addRule("range-" + i, "{ temp: value >= " + low + " && value <= " + high + " }");
        }

        assertThat(mvel.match("{\"temp\": 425}")).containsExactly("range-42");
        assertThat(mvel.match("{\"temp\": -5}")).isEmpty();
    }

    // ── Where clause ────────────────────────────────────────────────────

    @Test
    void whereClause_filtersMatchedRules() {
        var mvel = EventMatcher.create();
        mvel.addRule("critical-alert", "{ type: \"alert\" } where severity == \"critical\"");
        mvel.addRule("any-alert", "{ type: \"alert\" }");

        var result = mvel.match("{\"type\": \"alert\", \"severity\": \"critical\"}");
        assertThat(result).containsExactlyInAnyOrder("critical-alert", "any-alert");

        var lowResult = mvel.match("{\"type\": \"alert\", \"severity\": \"low\"}");
        assertThat(lowResult).containsExactly("any-alert");
    }

    // ── Shared-prefix radix ─────────────────────────────────────────────

    @Test
    void sharedPrefix_urlPatterns() {
        var mvel = EventMatcher.create();
        String base = "https://api.example.com/v2/resources/";
        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i, "{ url: \"" + base + "tenant-" + i + "/data\" }");
        }

        assertThat(mvel.match("{\"url\": \"" + base + "tenant-42/data\"}")).containsExactly("rule-42");
        assertThat(mvel.match("{\"url\": \"" + base + "tenant-999/data\"}")).isEmpty();
    }

    // ── Adversarial selectivity ─────────────────────────────────────────

    @Test
    void adversarialSelectivity_selectiveFieldLast() {
        var mvel = EventMatcher.create();
        for (int i = 0; i < 100; i++) {
            mvel.addRule("rule-" + i,
                "{ f0: \"common\", f1: \"common\", f2: \"common\", f3: \"common\", " +
                "f4: \"common\", f5: \"common\", f6: \"common\", f7: \"common\", " +
                "f8: \"unique-" + i + "\" }");
        }

        String json = "{\"f0\":\"common\",\"f1\":\"common\",\"f2\":\"common\",\"f3\":\"common\"," +
                       "\"f4\":\"common\",\"f5\":\"common\",\"f6\":\"common\",\"f7\":\"common\"," +
                       "\"f8\":\"unique-42\"}";
        assertThat(mvel.match(json)).containsExactly("rule-42");
    }

    // ── High rule count ─────────────────────────────────────────────────

    @Test
    void highRuleCount_50kRules() {
        var mvel = EventMatcher.create();
        for (int i = 0; i < 50_000; i++) {
            mvel.addRule("rule-" + i, "{ id: \"id-" + i + "\" }");
        }

        assertThat(mvel.match("{\"id\": \"id-25000\"}")).containsExactly("rule-25000");
        assertThat(mvel.match("{\"id\": \"id-49999\"}")).containsExactly("rule-49999");
        assertThat(mvel.match("{\"id\": \"no-match\"}")).isEmpty();
    }

    // ── Multi-field (existing scenario) ─────────────────────────────────

    @Test
    void multiField_jsonInput() throws Exception {
        var mvel = EventMatcher.create();
        var ruler = new Machine();
        String json = "{\"source\": \"aws.ec2\", \"detail\": {\"state\": \"running\", \"region\": \"us-east-1\"}}";

        for (int i = 0; i < 100; i++) {
            String src = "source-" + i;
            mvel.addRule("rule-" + i, "{ source: \"" + src + "\", detail.state: \"running\" }");
            ruler.addRule("rule-" + i, "{\"source\": [\"" + src + "\"], \"detail\": {\"state\": [\"running\"]}}");
        }
        mvel.addRule("target", "{ source: \"aws.ec2\", detail.state: \"running\" }");
        ruler.addRule("target", "{\"source\": [\"aws.ec2\"], \"detail\": {\"state\": [\"running\"]}}");

        assertThat(mvel.match(json)).containsExactly("target");
        assertThat(ruler.rulesForJSONEvent(json)).containsExactly("target");
    }
}
