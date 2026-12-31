package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchExpressionSupportTest {

    @Test
    void matchingEvent_cloudRouting() {
        assertThat(MatchExpressionSupport.matches(
            Map.of("source", "aws.ec2"),
            "{ source: \"aws.ec2\" }"))
            .isTrue();
    }

    @Test
    void nonMatchingEvent_wrongSource() {
        assertThat(MatchExpressionSupport.matches(
            Map.of("source", "aws.s3"),
            "{ source: \"aws.ec2\" }"))
            .isFalse();
    }

    @Test
    void cachedMatcher_samePatternReused() {
        String pattern = "{ source: \"aws.ec2\" }";
        MatchExpressionSupport.matches(Map.of("source", "aws.ec2"), pattern);
        MatchExpressionSupport.matches(Map.of("source", "aws.ec2"), pattern);
        assertThat(MatchExpressionSupport.matches(
            Map.of("source", "aws.ec2"), pattern)).isTrue();
    }

    @Test
    void differentPatterns_isolatedMatchers() {
        assertThat(MatchExpressionSupport.matches(
            Map.of("source", "aws.ec2"),
            "{ source: \"aws.ec2\" }")).isTrue();

        assertThat(MatchExpressionSupport.matches(
            Map.of("source", "aws.ec2"),
            "{ source: \"aws.s3\" }")).isFalse();
    }

    @Test
    void nonMapEvent_throwsException() {
        assertThatThrownBy(() ->
            MatchExpressionSupport.matches("not-a-map", "{ source: \"x\" }"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
