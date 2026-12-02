package org.mvel3.interpreter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

public class ArithmeticOps {

    public static Object add(Object left, Object right) {
        if (left instanceof String || right instanceof String) {
            return String.valueOf(left) + String.valueOf(right);
        }
        return numericOp(left, right, Op.ADD);
    }

    public static Object subtract(Object left, Object right) {
        return numericOp(left, right, Op.SUBTRACT);
    }

    public static Object multiply(Object left, Object right) {
        return numericOp(left, right, Op.MULTIPLY);
    }

    public static Object divide(Object left, Object right) {
        return numericOp(left, right, Op.DIVIDE);
    }

    public static Object modulo(Object left, Object right) {
        return numericOp(left, right, Op.MODULO);
    }

    public static Object negate(Object val) {
        if (val instanceof Integer i) return -i;
        if (val instanceof Long l) return -l;
        if (val instanceof Double d) return -d;
        if (val instanceof Float f) return -f;
        if (val instanceof BigDecimal bd) return bd.negate();
        if (val instanceof BigInteger bi) return bi.negate();
        throw new ArithmeticException("Cannot negate: " + val);
    }

    private enum Op { ADD, SUBTRACT, MULTIPLY, DIVIDE, MODULO }

    private static Object numericOp(Object left, Object right, Op op) {
        if (!(left instanceof Number l) || !(right instanceof Number r)) {
            throw new ArithmeticException(
                    "Cannot perform arithmetic on " + typeName(left) + " and " + typeName(right));
        }
        if (l instanceof BigDecimal || r instanceof BigDecimal) {
            BigDecimal bl = toBigDecimal(l);
            BigDecimal br = toBigDecimal(r);
            return switch (op) {
                case ADD -> bl.add(br);
                case SUBTRACT -> bl.subtract(br);
                case MULTIPLY -> bl.multiply(br);
                case DIVIDE -> bl.divide(br, MathContext.DECIMAL128);
                case MODULO -> bl.remainder(br);
            };
        }
        if (l instanceof BigInteger || r instanceof BigInteger) {
            BigInteger bl = toBigInteger(l);
            BigInteger br = toBigInteger(r);
            return switch (op) {
                case ADD -> bl.add(br);
                case SUBTRACT -> bl.subtract(br);
                case MULTIPLY -> bl.multiply(br);
                case DIVIDE -> bl.divide(br);
                case MODULO -> bl.remainder(br);
            };
        }
        if (l instanceof Double || r instanceof Double ||
                l instanceof Float || r instanceof Float) {
            double dl = l.doubleValue();
            double dr = r.doubleValue();
            return switch (op) {
                case ADD -> dl + dr;
                case SUBTRACT -> dl - dr;
                case MULTIPLY -> dl * dr;
                case DIVIDE -> dl / dr;
                case MODULO -> dl % dr;
            };
        }
        if (l instanceof Long || r instanceof Long) {
            long ll = l.longValue();
            long lr = r.longValue();
            return switch (op) {
                case ADD -> ll + lr;
                case SUBTRACT -> ll - lr;
                case MULTIPLY -> ll * lr;
                case DIVIDE -> ll / lr;
                case MODULO -> ll % lr;
            };
        }
        int il = l.intValue();
        int ir = r.intValue();
        return switch (op) {
            case ADD -> il + ir;
            case SUBTRACT -> il - ir;
            case MULTIPLY -> il * ir;
            case DIVIDE -> il / ir;
            case MODULO -> il % ir;
        };
    }

    private static BigDecimal toBigDecimal(Number n) {
        if (n instanceof BigDecimal bd) return bd;
        if (n instanceof BigInteger bi) return new BigDecimal(bi);
        if (n instanceof Double || n instanceof Float) return BigDecimal.valueOf(n.doubleValue());
        return BigDecimal.valueOf(n.longValue());
    }

    private static BigInteger toBigInteger(Number n) {
        if (n instanceof BigInteger bi) return bi;
        return BigInteger.valueOf(n.longValue());
    }

    static String typeName(Object o) {
        return o == null ? "null" : o.getClass().getSimpleName();
    }
}
