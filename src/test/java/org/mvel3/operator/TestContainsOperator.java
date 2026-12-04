package org.mvel3.operator;

import java.util.Collection;

@InfixOperator("contains")
public class TestContainsOperator {
    public static boolean contains(@Left Collection<?> collection, @Right Object element) {
        return collection.contains(element);
    }
}
