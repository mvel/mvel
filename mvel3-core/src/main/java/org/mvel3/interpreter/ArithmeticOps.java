package org.mvel3.interpreter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

public class ArithmeticOps {

    public static Object add(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li + ri;}
        if (left instanceof String || right instanceof String) {
            return String.valueOf(left) + String.valueOf(right);
        }
        if (left instanceof Double ld && right instanceof Double rd) {return ld + rd;}
        if (left instanceof Long ll && right instanceof Long rl) {return ll + rl;}
        return numericOpSlow(left, right, Op.ADD);
    }

    public static Object subtract(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li - ri;}
        if (left instanceof Double ld && right instanceof Double rd) {return ld - rd;}
        if (left instanceof Long ll && right instanceof Long rl) {return ll - rl;}
        return numericOpSlow(left, right, Op.SUBTRACT);
    }

    public static Object multiply(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li * ri;}
        if (left instanceof Double ld && right instanceof Double rd) {return ld * rd;}
        if (left instanceof Long ll && right instanceof Long rl) {return ll * rl;}
        return numericOpSlow(left, right, Op.MULTIPLY);
    }

    public static Object divide(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li / ri;}
        if (left instanceof Double ld && right instanceof Double rd) {return ld / rd;}
        if (left instanceof Long ll && right instanceof Long rl) {return ll / rl;}
        return numericOpSlow(left, right, Op.DIVIDE);
    }

    public static Object modulo(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li % ri;}
        if (left instanceof Double ld && right instanceof Double rd) {return ld % rd;}
        if (left instanceof Long ll && right instanceof Long rl) {return ll % rl;}
        return numericOpSlow(left, right, Op.MODULO);
    }

    public static Object shiftLeft(Object left, Object right) {
        if (left instanceof Integer l && right instanceof Integer r) {return l << r;}
        return ((Number) left).longValue() << ((Number) right).intValue();
    }

    public static Object shiftRight(Object left, Object right) {
        if (left instanceof Integer l && right instanceof Integer r) {return l >> r;}
        return ((Number) left).longValue() >> ((Number) right).intValue();
    }

    public static Object unsignedShiftRight(Object left, Object right) {
        if (left instanceof Integer l && right instanceof Integer r) {return l >>> r;}
        return ((Number) left).longValue() >>> ((Number) right).intValue();
    }

    public static Object pow(Object base, Object exponent) {
        return Math.pow(((Number) base).doubleValue(), ((Number) exponent).doubleValue());
    }

    public static Object increment(Object val) {
        if (val instanceof Integer i) {return i + 1;}
        if (val instanceof Long l) {return l + 1L;}
        if (val instanceof Double d) {return d + 1.0;}
        if (val instanceof Float f) {return f + 1.0f;}
        return add(val, 1);
    }

    public static Object decrement(Object val) {
        if (val instanceof Integer i) {return i - 1;}
        if (val instanceof Long l) {return l - 1L;}
        if (val instanceof Double d) {return d - 1.0;}
        if (val instanceof Float f) {return f - 1.0f;}
        return subtract(val, 1);
    }

    public static Object negate(Object val) {
        if (val instanceof Integer i) {return -i;}
        if (val instanceof Long l) {return -l;}
        if (val instanceof Double d) {return -d;}
        if (val instanceof Float f) {return -f;}
        if (val instanceof BigDecimal bd) {return bd.negate();}
        if (val instanceof BigInteger bi) {return bi.negate();}
        throw new ArithmeticException("Cannot negate: " + val);
    }

    static boolean intEquals(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li.intValue() == ri.intValue();}
        if (left == right) {return true;}
        if (left == null || right == null) {return false;}
        if (left instanceof Number l && right instanceof Number r) {
            if (l instanceof Long ll && r instanceof Long rl) {return ll.longValue() == rl.longValue();}
            return Double.compare(l.doubleValue(), r.doubleValue()) == 0;
        }
        return left.equals(right);
    }

    static int intCompare(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return Integer.compare(li, ri);}
        if (left instanceof Long ll && right instanceof Long rl) {return Long.compare(ll, rl);}
        if (left instanceof Number nl && right instanceof Number nr) {
            return Double.compare(nl.doubleValue(), nr.doubleValue());
        }
        if (left instanceof Comparable l && right instanceof Comparable r) {
            try {
                @SuppressWarnings("unchecked")
                int result = l.compareTo(r);
                return result;
            } catch (ClassCastException ignored) {
            }
        }
        if (right instanceof Number nr) {
            org.mvel3.util.ScalarTypeInfo info = org.mvel3.util.ScalarTypeInfo.of(left.getClass());
            if (info != null && info.lane() == org.mvel3.util.ScalarTypeInfo.PrimitiveLane.DOUBLE) {
                return Double.compare(info.extractDouble(left), nr.doubleValue());
            }
            if (info != null && info.lane() == org.mvel3.util.ScalarTypeInfo.PrimitiveLane.LONG) {
                return Long.compare(info.extractLong(left), nr.longValue());
            }
            try {
                java.lang.reflect.Method toCrisp    = left.getClass().getMethod("toCrisp");
                Object                   crispValue = toCrisp.invoke(left);
                if (crispValue instanceof Number cn) {
                    return Double.compare(cn.doubleValue(), nr.doubleValue());
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        if (left instanceof Number nl) {
            org.mvel3.util.ScalarTypeInfo info = org.mvel3.util.ScalarTypeInfo.of(right.getClass());
            if (info != null && info.lane() == org.mvel3.util.ScalarTypeInfo.PrimitiveLane.DOUBLE) {
                return Double.compare(nl.doubleValue(), info.extractDouble(right));
            }
            if (info != null && info.lane() == org.mvel3.util.ScalarTypeInfo.PrimitiveLane.LONG) {
                return Long.compare(nl.longValue(), info.extractLong(right));
            }
            try {
                java.lang.reflect.Method toCrisp    = right.getClass().getMethod("toCrisp");
                Object                   crispValue = toCrisp.invoke(right);
                if (crispValue instanceof Number cn) {
                    return Double.compare(nl.doubleValue(), cn.doubleValue());
                }
            } catch (ReflectiveOperationException ignored) {}
        }
        throw new IllegalArgumentException(
                "Cannot compare " + typeName(left) + " and " + typeName(right));
    }

    private enum Op {ADD, SUBTRACT, MULTIPLY, DIVIDE, MODULO}

    private static Object numericOpSlow(Object left, Object right, Op op) {
        if (!(left instanceof Number l) || !(right instanceof Number r)) {
            throw new ArithmeticException(
                    "Cannot perform arithmetic on " + typeName(left) + " and " + typeName(right));
        }
        if (isIntWidth(l) && isIntWidth(r)) {
            int il = l.intValue();
            int ir = r.intValue();
            return intOp(il, ir, op);
        }
        if (l instanceof Double || r instanceof Double
            || l instanceof Float || r instanceof Float) {
            return doubleOp(l.doubleValue(), r.doubleValue(), op);
        }
        if (l instanceof Long || r instanceof Long) {
            return longOp(l.longValue(), r.longValue(), op);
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
        return intOp(l.intValue(), r.intValue(), op);
    }

    private static Object intOp(int l, int r, Op op) {
        return switch (op) {
            case ADD -> l + r;
            case SUBTRACT -> l - r;
            case MULTIPLY -> l * r;
            case DIVIDE -> l / r;
            case MODULO -> l % r;
        };
    }

    private static Object doubleOp(double l, double r, Op op) {
        return switch (op) {
            case ADD -> l + r;
            case SUBTRACT -> l - r;
            case MULTIPLY -> l * r;
            case DIVIDE -> l / r;
            case MODULO -> l % r;
        };
    }

    private static Object longOp(long l, long r, Op op) {
        return switch (op) {
            case ADD -> l + r;
            case SUBTRACT -> l - r;
            case MULTIPLY -> l * r;
            case DIVIDE -> l / r;
            case MODULO -> l % r;
        };
    }

    private static boolean isIntWidth(Number n) {
        return n instanceof Integer || n instanceof Short || n instanceof Byte;
    }

    private static BigDecimal toBigDecimal(Number n) {
        if (n instanceof BigDecimal bd) {return bd;}
        if (n instanceof BigInteger bi) {return new BigDecimal(bi);}
        if (n instanceof Double || n instanceof Float) {return BigDecimal.valueOf(n.doubleValue());}
        return BigDecimal.valueOf(n.longValue());
    }

    private static BigInteger toBigInteger(Number n) {
        if (n instanceof BigInteger bi) {return bi;}
        return BigInteger.valueOf(n.longValue());
    }

    static String typeName(Object o) {
        return o == null ? "null" : o.getClass().getSimpleName();
    }
}
