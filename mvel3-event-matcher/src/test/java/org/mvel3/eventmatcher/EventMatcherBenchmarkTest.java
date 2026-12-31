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
