package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.AbstractMembershipFunction;

public class GaussianMembership extends AbstractMembershipFunction {
    private final double center, sigma;

    public GaussianMembership(String name, double center, double sigma) {
        super(name);
        this.center = center;
        this.sigma = sigma;
    }

    @Override
    protected double computeDegree(double value) {
        double exponent = -0.5 * Math.pow((value - center) / sigma, 2);
        return Math.exp(exponent);
    }

    @Override
    public double[] domain() {
        return new double[]{center - 4 * sigma, center + 4 * sigma};
    }


    @Override
    public double peak() {
        return center;
    }
}
