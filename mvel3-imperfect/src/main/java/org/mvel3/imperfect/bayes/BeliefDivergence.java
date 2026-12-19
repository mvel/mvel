package org.mvel3.imperfect.bayes;

public record BeliefDivergence(
    String agentA,
    String agentB,
    String variable,
    double klDivergence,
    double klDivergenceReverse,
    double totalVariation
) {}
