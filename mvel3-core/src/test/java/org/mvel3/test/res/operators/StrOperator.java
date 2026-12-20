package org.mvel3.test.res.operators;

import org.mvel3.operator.Arg;
import org.mvel3.operator.InfixOperator;
import org.mvel3.operator.Left;
import org.mvel3.operator.Right;

@InfixOperator("str")
public class StrOperator {
    public static boolean str(@Left String left, @Right Object right, @Arg String operation) {
        return switch (operation) {
            case "startsWith" -> left.startsWith((String) right);
            case "endsWith" -> left.endsWith((String) right);
            case "length" -> left.length() == ((Number) right).intValue();
            default -> throw new IllegalArgumentException("Unknown str operation: " + operation);
        };
    }
}
