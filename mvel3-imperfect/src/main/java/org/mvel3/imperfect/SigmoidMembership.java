package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.AbstractMembershipFunction;

public class SigmoidMembership extends AbstractMembershipFunction {
    private final double center, slope;

    public SigmoidMembership(String name, double center, double slope) {
        super(name);
        this.center = center;
        this.slope = slope;
    }

    @Override
    protected double computeDegree(double value) {
        return 1.0 / (1.0 + Math.exp(-slope * (value - center)));
    }

    @Override
    public double[] domain() {
        double range = 4.0 / Math.abs(slope);
        return new double[]{center - range, center + range};
    }


    @Override
    public double peak() {
        return center;
    }
}
