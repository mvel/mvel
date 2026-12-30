package org.mvel3.compiler;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AnnotationProcessingConfigTest {

    @Test
    void configuredWhenProcessorPathPresent() {
        var config = new AnnotationProcessingConfig(
                List.of(), List.of(Path.of("/lib/processor.jar")), Map.of());
        assertThat(config.isConfigured()).isTrue();
    }

    @Test
    void notConfiguredWhenProcessorPathEmpty() {
        var config = new AnnotationProcessingConfig(List.of(), List.of(), Map.of());
        assertThat(config.isConfigured()).isFalse();
    }

    @Test
    void nullArgumentsDefaultToEmpty() {
        var config = new AnnotationProcessingConfig(null, null, null);
        assertThat(config.processorClassNames()).isEmpty();
        assertThat(config.processorPath()).isEmpty();
        assertThat(config.options()).isEmpty();
        assertThat(config.isConfigured()).isFalse();
    }
}
