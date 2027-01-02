package org.mvel3.eventmatcher.trie;

import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.assertj.core.api.Assertions.assertThat;

class ByteTrieTest {

    private BitSet matchInto(ByteTrie trie, String field, String value) {
        BitSet result = new BitSet();
        trie.matchInto(field, value.getBytes(java.nio.charset.StandardCharsets.UTF_8), result);
        return result;
    }

    @Test
    void singleExactMatchHit_inventoryLookup() {
        var trie = new ByteTrie();
        trie.addExact("sku", "WIDGET-001", 0);

        assertThat(matchInto(trie, "sku", "WIDGET-001").get(0)).isTrue();
    }

    @Test
    void singleExactMatchMiss_unknownSku() {
        var trie = new ByteTrie();
        trie.addExact("sku", "WIDGET-001", 0);

        assertThat(matchInto(trie, "sku", "GADGET-999").isEmpty()).isTrue();
    }

    @Test
    void multipleRulesSameField_orSemantics() {
        var trie = new ByteTrie();
        trie.addExact("region", "us-east-1", 0);
        trie.addExact("region", "us-west-2", 1);
        trie.addExact("region", "us-east-1", 2);

        BitSet east = matchInto(trie, "region", "us-east-1");
        assertThat(east.get(0)).isTrue();
        assertThat(east.get(1)).isFalse();
        assertThat(east.get(2)).isTrue();

        BitSet west = matchInto(trie, "region", "us-west-2");
        assertThat(west.get(0)).isFalse();
        assertThat(west.get(1)).isTrue();
    }

    @Test
    void emptyTrie_returnsEmptySet() {
        var trie = new ByteTrie();
        assertThat(matchInto(trie, "any", "value").isEmpty()).isTrue();
    }

    @Test
    void utf8MultibyteCityNames() {
        var trie = new ByteTrie();
        trie.addExact("city", "München", 0);
        trie.addExact("city", "東京", 1);

        assertThat(matchInto(trie, "city", "München").get(0)).isTrue();
        assertThat(matchInto(trie, "city", "東京").get(1)).isTrue();
        assertThat(matchInto(trie, "city", "London").isEmpty()).isTrue();
    }

    @Test
    void prefixMatchHit_awsSourceRouting() {
        var trie = new ByteTrie();
        trie.addPrefix("source", "aws.", 0);

        assertThat(matchInto(trie, "source", "aws.ec2").get(0)).isTrue();
        assertThat(matchInto(trie, "source", "aws.s3").get(0)).isTrue();
    }

    @Test
    void prefixMatchMiss_differentProvider() {
        var trie = new ByteTrie();
        trie.addPrefix("source", "aws.", 0);

        assertThat(matchInto(trie, "source", "gcp.compute").isEmpty()).isTrue();
    }

    @Test
    void prefixMatchExactBoundary_prefixEqualsValue() {
        var trie = new ByteTrie();
        trie.addPrefix("path", "/api/", 0);

        assertThat(matchInto(trie, "path", "/api/").get(0)).isTrue();
        assertThat(matchInto(trie, "path", "/api/users").get(0)).isTrue();
        assertThat(matchInto(trie, "path", "/api").isEmpty()).isTrue();
    }

    @Test
    void containsMatch_exactMatchPresent() {
        var trie = new ByteTrie();
        trie.addExact("source", "aws.ec2", 0);
        trie.addExact("source", "aws.s3", 1);

        assertThat(trie.containsMatch("source", "aws.ec2".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0)).isTrue();
        assertThat(trie.containsMatch("source", "aws.s3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 1)).isTrue();
    }

    @Test
    void containsMatch_ruleNotRegisteredOnField() {
        var trie = new ByteTrie();
        trie.addExact("source", "aws.ec2", 0);

        assertThat(trie.containsMatch("source", "aws.ec2".getBytes(java.nio.charset.StandardCharsets.UTF_8), 1)).isFalse();
    }

    @Test
    void containsMatch_prefixMatch() {
        var trie = new ByteTrie();
        trie.addPrefix("source", "aws.", 0);

        assertThat(trie.containsMatch("source", "aws.ec2".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0)).isTrue();
        assertThat(trie.containsMatch("source", "aws.s3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0)).isTrue();
    }

    @Test
    void containsMatch_valueMismatch() {
        var trie = new ByteTrie();
        trie.addExact("source", "aws.ec2", 0);

        assertThat(trie.containsMatch("source", "aws.s3".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0)).isFalse();
    }

    @Test
    void containsMatch_unknownField() {
        var trie = new ByteTrie();
        trie.addExact("source", "aws.ec2", 0);

        assertThat(trie.containsMatch("other", "aws.ec2".getBytes(java.nio.charset.StandardCharsets.UTF_8), 0)).isFalse();
    }
}
