package org.mvel3.eventmatcher;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EventFlattenerTest {

    @Test
    void flattenNestedMap_ec2Event() {
        Map<String, Object> nested = Map.of(
            "source", "aws.ec2",
            "detail", Map.of("state", "running", "instanceId", "i-1234")
        );

        Map<String, Object> flat = EventFlattener.flatten(nested);

        assertThat(flat).containsEntry("source", "aws.ec2");
        assertThat(flat).containsEntry("detail.state", "running");
        assertThat(flat).containsEntry("detail.instanceId", "i-1234");
    }

    @Test
    void alreadyFlatMap_unchanged() {
        Map<String, Object> flat = Map.of("source", "aws.ec2", "region", "us-east-1");

        Map<String, Object> result = EventFlattener.flatten(flat);
        assertThat(result).containsEntry("source", "aws.ec2");
        assertThat(result).containsEntry("region", "us-east-1");
        assertThat(result).hasSize(2);
    }

    @Test
    void deeplyNested_threeLevels() {
        Map<String, Object> nested = Map.of(
            "detail", Map.of("instance", Map.of("state", "running"))
        );

        assertThat(EventFlattener.flatten(nested))
            .containsEntry("detail.instance.state", "running");
    }

    @Test
    void mixedDepths() {
        Map<String, Object> nested = Map.of(
            "source", "aws.ec2",
            "detail", Map.of("state", "running"),
            "region", "us-east-1"
        );

        Map<String, Object> flat = EventFlattener.flatten(nested);
        assertThat(flat).hasSize(3);
        assertThat(flat).containsEntry("source", "aws.ec2");
        assertThat(flat).containsEntry("detail.state", "running");
        assertThat(flat).containsEntry("region", "us-east-1");
    }
}
