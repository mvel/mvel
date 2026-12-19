package org.mvel3.imperfect.bayes;

public record ModelScore(
    double score,
    double logLikelihood,
    int freeParameters,
    int observations,
    String criterion
) {}
