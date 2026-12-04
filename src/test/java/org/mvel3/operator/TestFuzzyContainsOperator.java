package org.mvel3.operator;

import java.util.Collection;

@InfixOperator(value = "contains", imperfect = true)
public class TestFuzzyContainsOperator {
    public static double contains(@Left Collection<?> collection, @Right Object element) {
        return collection.contains(element) ? 1.0 : 0.0;
    }
}
