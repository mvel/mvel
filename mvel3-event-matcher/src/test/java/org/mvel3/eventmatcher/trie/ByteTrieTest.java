package org.mvel3.eventmatcher.trie;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ByteTrieTest {

    @Test
    void singleExactMatchHit_inventoryLookup() {
        var trie = new ByteTrie<String>();
        trie.addExact("sku", "WIDGET-001", "restock-rule");

        assertThat(trie.match("sku", "WIDGET-001")).containsExactly("restock-rule");
    }

    @Test
    void singleExactMatchMiss_unknownSku() {
        var trie = new ByteTrie<String>();
        trie.addExact("sku", "WIDGET-001", "restock-rule");

        assertThat(trie.match("sku", "GADGET-999")).isEmpty();
    }

    @Test
    void multipleRulesSameField_orSemantics() {
        var trie = new ByteTrie<String>();
        trie.addExact("region", "us-east-1", "east-rule");
        trie.addExact("region", "us-west-2", "west-rule");
        trie.addExact("region", "us-east-1", "backup-rule");

        assertThat(trie.match("region", "us-east-1"))
            .containsExactlyInAnyOrder("east-rule", "backup-rule");
        assertThat(trie.match("region", "us-west-2"))
            .containsExactly("west-rule");
    }

    @Test
    void emptyTrie_returnsEmptySet() {
        var trie = new ByteTrie<String>();
        assertThat(trie.match("any", "value")).isEmpty();
    }

    @Test
    void utf8MultibyteCityNames() {
        var trie = new ByteTrie<String>();
        trie.addExact("city", "München", "munich-rule");
        trie.addExact("city", "東京", "tokyo-rule");

        assertThat(trie.match("city", "München")).containsExactly("munich-rule");
        assertThat(trie.match("city", "東京")).containsExactly("tokyo-rule");
        assertThat(trie.match("city", "London")).isEmpty();
    }

    @Test
    void prefixMatchHit_awsSourceRouting() {
        var trie = new ByteTrie<String>();
        trie.addPrefix("source", "aws.", "aws-rule");

        assertThat(trie.match("source", "aws.ec2")).containsExactly("aws-rule");
        assertThat(trie.match("source", "aws.s3")).containsExactly("aws-rule");
    }

    @Test
    void prefixMatchMiss_differentProvider() {
        var trie = new ByteTrie<String>();
        trie.addPrefix("source", "aws.", "aws-rule");

        assertThat(trie.match("source", "gcp.compute")).isEmpty();
    }

    @Test
    void prefixMatchExactBoundary_prefixEqualsValue() {
        var trie = new ByteTrie<String>();
        trie.addPrefix("path", "/api/", "api-rule");

        assertThat(trie.match("path", "/api/")).containsExactly("api-rule");
        assertThat(trie.match("path", "/api/users")).containsExactly("api-rule");
        assertThat(trie.match("path", "/api")).isEmpty();
    }


    @Test
    void containsMatch_exactMatchPresent() {
        var trie = new ByteTrie<String>();
        trie.addExact("source", "aws.ec2", "ec2-rule");
        trie.addExact("source", "aws.s3", "s3-rule");

        assertThat(trie.containsMatch("source", "aws.ec2", "ec2-rule")).isTrue();
        assertThat(trie.containsMatch("source", "aws.s3", "s3-rule")).isTrue();
    }

    @Test
    void containsMatch_ruleNotRegisteredOnField() {
        var trie = new ByteTrie<String>();
        trie.addExact("source", "aws.ec2", "ec2-rule");

        assertThat(trie.containsMatch("source", "aws.ec2", "other-rule")).isFalse();
    }

    @Test
    void containsMatch_prefixMatch() {
        var trie = new ByteTrie<String>();
        trie.addPrefix("source", "aws.", "aws-rule");

        assertThat(trie.containsMatch("source", "aws.ec2", "aws-rule")).isTrue();
        assertThat(trie.containsMatch("source", "aws.s3", "aws-rule")).isTrue();
    }

    @Test
    void containsMatch_valueMismatch() {
        var trie = new ByteTrie<String>();
        trie.addExact("source", "aws.ec2", "ec2-rule");

        assertThat(trie.containsMatch("source", "aws.s3", "ec2-rule")).isFalse();
    }

    @Test
    void containsMatch_unknownField() {
        var trie = new ByteTrie<String>();
        trie.addExact("source", "aws.ec2", "ec2-rule");

        assertThat(trie.containsMatch("other", "aws.ec2", "ec2-rule")).isFalse();
    }
}
