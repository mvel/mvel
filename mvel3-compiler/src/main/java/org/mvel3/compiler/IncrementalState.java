package org.mvel3.compiler;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public record IncrementalState(
        @JsonProperty("version") int version,
        @JsonProperty("files") Map<String, FileState> files
) {
    public static final int CURRENT_VERSION = 1;

    @JsonCreator
    public IncrementalState {}
}
