package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

import java.util.Collection;

@InfixOperator("contains")
public class ContainsOperatorFixture {
    public static boolean contains(@Left Collection<?> collection, @Right Object element) {
        return collection.contains(element);
    }
}
