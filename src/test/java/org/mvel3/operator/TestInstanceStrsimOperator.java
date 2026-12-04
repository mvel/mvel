package org.mvel3.operator;

@InfixOperator("isim")
public class TestInstanceStrsimOperator {

    private final double threshold;

    public TestInstanceStrsimOperator(@Arg double threshold) {
        this.threshold = threshold;
    }

    public double eval(@Left String a, @Right String b) {
        double similarity = a.equalsIgnoreCase(b) ? 1.0 : 0.0;
        return similarity >= threshold ? similarity : 0.0;
    }
}
