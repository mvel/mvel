package org.mvel3.test.res.operators;

import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

import java.util.Collection;

@InfixOperator("in")
public class ContainsOperator {
    public static boolean in(@Left Object element, @Right Collection<?> collection) {
        return collection.contains(element);
    }
}
