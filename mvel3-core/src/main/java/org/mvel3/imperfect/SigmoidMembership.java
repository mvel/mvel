package org.mvel3.imperfect;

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
}
