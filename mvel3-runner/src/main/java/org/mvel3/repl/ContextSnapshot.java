package org.mvel3.repl;

import java.util.Set;

public record ContextSnapshot(
        Set<String> variableNames,
        Set<String> methodNames,
        Set<String> typeNames,
        Set<String> imports) {
    public ContextSnapshot {
        variableNames = Set.copyOf(variableNames);
        methodNames = Set.copyOf(methodNames);
        typeNames = Set.copyOf(typeNames);
        imports = Set.copyOf(imports);
    }
}
