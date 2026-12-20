package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

import java.util.Collection;

@InfixOperator(value = "contains", imperfect = true)
public class ImperfectContainsOperator {
    public static double contains(@Left Collection<?> collection, @Right Object element) {
        return collection.contains(element) ? 1.0 : 0.0;
    }
}
