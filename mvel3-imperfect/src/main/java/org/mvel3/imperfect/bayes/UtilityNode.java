package org.mvel3.imperfect.bayes;

public record UtilityNode(
    String name,
    String[] parents,
    double[] utilities
) {}
