package org.mvel3.compiler;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;
import java.util.Set;

public record IncrementalState(
        @JsonProperty("version") int version,
        @JsonProperty("files") Map<String, FileState> files,
        @JsonProperty("processorGeneratedOutputs") Set<String> processorGeneratedOutputs
) {
    public static final int CURRENT_VERSION = 2;

    @JsonCreator
    public IncrementalState {
        if (processorGeneratedOutputs == null) {
            processorGeneratedOutputs = Set.of();
        }
    }
}
