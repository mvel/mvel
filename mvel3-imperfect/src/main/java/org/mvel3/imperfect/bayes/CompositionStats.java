package org.mvel3.imperfect.bayes;

public record CompositionStats(
    int slotsUpdated,
    int slotsSkipped,
    int linksTransferred,
    long totalPropagationNanos
) {}
