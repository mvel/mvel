package org.mvel3.imperfect.bayes;

public record EdgeSpec(
    String from,
    String to,
    String rationale,
    SpecStatus status
) {}
