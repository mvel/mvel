package org.mvel3.imperfect.bayes;

public record CalibrationBin(
    double lowerBound,
    double upperBound,
    double meanPredicted,
    double observedFrequency,
    int count
) {}
