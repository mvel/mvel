package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.AbstractMembershipFunction;

public class TriangularMembership extends AbstractMembershipFunction {
    private final double left, center, right;

    public TriangularMembership(String name, double left, double center, double right) {
        super(name);
        this.left = left;
        this.center = center;
        this.right = right;
    }

    @Override
    protected double computeDegree(double value) {
        if (value <= left || value >= right) return 0.0;
        if (value <= center) return (value - left) / (center - left);
        return (right - value) / (right - center);
    }

    @Override
    public double[] domain() {
        return new double[]{left, right};
    }


    @Override
    public double peak() {
        return center;
    }
}
