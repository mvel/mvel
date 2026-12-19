package org.mvel3.imperfect.bayes;

import java.util.List;

public record VariableSpec(
        String name,
        List<String> outcomes,
        String description,
        SpecStatus status,
        CptSpec cptSpec
) {
    public VariableSpec {
        outcomes = List.copyOf(outcomes);
    }
}
