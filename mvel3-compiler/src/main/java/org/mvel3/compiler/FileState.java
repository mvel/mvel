package org.mvel3.compiler;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Set;

public record FileState(
        @JsonProperty("relativePath") String relativePath,
        @JsonProperty("lastModified") long lastModified,
        @JsonProperty("contentHash") String contentHash,
        @JsonProperty("abiHash") String abiHash,
        @JsonProperty("outputClassNames") Set<String> outputClassNames,
        @JsonProperty("referencedFqns") Set<String> referencedFqns
) {
    @JsonCreator
    public FileState {}
}
