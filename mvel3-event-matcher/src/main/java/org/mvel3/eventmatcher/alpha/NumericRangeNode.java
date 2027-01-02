package org.mvel3.eventmatcher.alpha;

import java.util.Set;

public class NumericRangeNode<R> implements AlphaNode<R> {

    private final double  lower;
    private final boolean lowerInclusive;
    private final double  upper;
    private final boolean upperInclusive;
    private final R       rule;
    private final int     ruleIndex;

    private NumericRangeNode(double lower, boolean lowerInclusive, double upper, boolean upperInclusive, R rule, int ruleIndex) {
        this.lower          = lower;
        this.lowerInclusive = lowerInclusive;
        this.upper          = upper;
        this.upperInclusive = upperInclusive;
        this.rule           = rule;
        this.ruleIndex      = ruleIndex;
    }

    public static <R> NumericRangeNode<R> greaterThan(double threshold, R rule, int ruleIndex) {
        return new NumericRangeNode<>(threshold, false, Double.POSITIVE_INFINITY, false, rule, ruleIndex);
    }

    public static <R> NumericRangeNode<R> greaterThanOrEqual(double threshold, R rule, int ruleIndex) {
        return new NumericRangeNode<>(threshold, true, Double.POSITIVE_INFINITY, false, rule, ruleIndex);
    }

    public static <R> NumericRangeNode<R> lessThan(double threshold, R rule, int ruleIndex) {
        return new NumericRangeNode<>(Double.NEGATIVE_INFINITY, false, threshold, false, rule, ruleIndex);
    }

    public static <R> NumericRangeNode<R> lessThanOrEqual(double threshold, R rule, int ruleIndex) {
        return new NumericRangeNode<>(Double.NEGATIVE_INFINITY, false, threshold, true, rule, ruleIndex);
    }

    public static <R> NumericRangeNode<R> equalTo(double value, R rule, int ruleIndex) {
        return new NumericRangeNode<>(value, true, value, true, rule, ruleIndex);
    }

    public static <R> NumericRangeNode<R> between(double lower, boolean lowerInclusive, double upper, boolean upperInclusive, R rule, int ruleIndex) {
        return new NumericRangeNode<>(lower, lowerInclusive, upper, upperInclusive, rule, ruleIndex);
    }

    @Override
    public Set<R> evaluate(Object value) {
        if (value == null) {return Set.of();}

        double d;
        if (value instanceof Number n) {
            d = n.doubleValue();
        } else {
            return Set.of();
        }

        boolean aboveLower = lower == Double.NEGATIVE_INFINITY || (lowerInclusive ? d >= lower : d > lower);
        boolean belowUpper = upper == Double.POSITIVE_INFINITY || (upperInclusive ? d <= upper : d < upper);

        return aboveLower && belowUpper ? Set.of(rule) : Set.of();
    }

    @Override
    public R getRule() {
        return rule;
    }

    @Override
    public int getRuleIndex() {
        return ruleIndex;
    }

    @Override
    public boolean test(Object value) {
        if (value == null) {return false;}
        if (!(value instanceof Number n)) {return false;}
        double  d          = n.doubleValue();
        boolean aboveLower = lower == Double.NEGATIVE_INFINITY || (lowerInclusive ? d >= lower : d > lower);
        boolean belowUpper = upper == Double.POSITIVE_INFINITY || (upperInclusive ? d <= upper : d < upper);
        return aboveLower && belowUpper;
    }

}
