package org.mvel3.imperfect;

import org.mvel3.imperfect.fuzzy.AbstractMembershipFunction;

public class TrapezoidalMembership extends AbstractMembershipFunction {
    private final double left, leftPlateau, rightPlateau, right;

    public TrapezoidalMembership(String name, double left, double leftPlateau,
                                  double rightPlateau, double right) {
        super(name);
        this.left = left;
        this.leftPlateau = leftPlateau;
        this.rightPlateau = rightPlateau;
        this.right = right;
    }

    @Override
    protected double computeDegree(double value) {
        if (value <= left || value >= right) return 0.0;
        if (value >= leftPlateau && value <= rightPlateau) return 1.0;
        if (value < leftPlateau) return (value - left) / (leftPlateau - left);
        return (right - value) / (right - rightPlateau);
    }

    @Override
    public double[] domain() {
        return new double[]{left, right};
    }


    @Override
    public double peak() {
        return (leftPlateau + rightPlateau) / 2.0;
    }
}
