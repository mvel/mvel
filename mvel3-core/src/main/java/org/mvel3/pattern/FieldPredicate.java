package org.mvel3.pattern;

public record FieldPredicate(
    String fieldPath,
    PredicateType type,
    Object value
) {}
