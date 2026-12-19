package org.mvel3.imperfect.bayes;

import java.util.List;

public record CalibrationCurve(
    List<CalibrationBin> bins,
    double brierScore
) {
    public CalibrationCurve {
        bins = List.copyOf(bins);
    }
}
