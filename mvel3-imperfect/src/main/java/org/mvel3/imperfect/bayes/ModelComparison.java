package org.mvel3.imperfect.bayes;

public record ModelComparison(
    ModelScore scoreA,
    ModelScore scoreB,
    String preferredModel,
    double scoreDifference
) {}
