package org.mvel3.compiler;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public record AnnotationProcessingConfig(
    List<String> processorClassNames,
    List<Path> processorPath,
    Map<String, String> options
) {
    public AnnotationProcessingConfig {
        processorClassNames = processorClassNames != null ? List.copyOf(processorClassNames) : List.of();
        processorPath = processorPath != null ? List.copyOf(processorPath) : List.of();
        options = options != null ? Map.copyOf(options) : Map.of();
    }

    public boolean isConfigured() {
        return !processorPath.isEmpty();
    }
}
