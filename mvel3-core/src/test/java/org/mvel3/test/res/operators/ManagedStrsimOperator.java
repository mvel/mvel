package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Lifecycle;
import org.mvel3.operator.Right;

@InfixOperator(value = "msim", lifecycle = Lifecycle.MANAGED)
public class ManagedStrsimOperator {

    private final String algorithm;

    public ManagedStrsimOperator(String algorithm) {
        this.algorithm = algorithm;
    }

    public double eval(@Left String a, @Right String b, @Arg double threshold) {
        double similarity;
        if ("exact".equals(algorithm)) {
            similarity = a.equals(b) ? 1.0 : 0.0;
        } else {
            similarity = a.equalsIgnoreCase(b) ? 1.0 : 0.0;
        }
        return similarity >= threshold ? similarity : 0.0;
    }
}
