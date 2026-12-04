package org.mvel3.operator;

@InfixOperator(value = "==", imperfect = true)
public class TestFuzzyEqualsOperator {
    public static double fuzzyEquals(@Left String a, @Right String b, @Arg double threshold) {
        double similarity = a.equalsIgnoreCase(b) ? 1.0 : 0.0;
        return similarity >= threshold ? similarity : 0.0;
    }
}
