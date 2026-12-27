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
        if (left instanceof BigInteger l) {return l.shiftLeft(integral(right, "shift by").intValue());}
        long distance = integral(right, "shift by").longValue();
        return integral(left, "shift") instanceof Long l ? (Object) (l << distance) : (Object) (intValue(left) << distance);
    }

    public static Object shiftRight(Object left, Object right) {
        if (left instanceof BigInteger l) {return l.shiftRight(integral(right, "shift by").intValue());}
        long distance = integral(right, "shift by").longValue();
        return integral(left, "shift") instanceof Long l ? (Object) (l >> distance) : (Object) (intValue(left) >> distance);
    }

    public static Object unsignedShiftRight(Object left, Object right) {
        long distance = integral(right, "shift by").longValue();
        return integral(left, "shift") instanceof Long l ? (Object) (l >>> distance) : (Object) (intValue(left) >>> distance);
    }

    public static Object bitAnd(Object left, Object right) {
        if (left instanceof Boolean l && right instanceof Boolean r) {return l & r;}
        Number l = bits(left, "use '&' on");
        Number r = bits(right, "use '&' on");
        if (l instanceof BigInteger || r instanceof BigInteger) {return toBigInteger(l).and(toBigInteger(r));}
        return l instanceof Long || r instanceof Long ? (Object) (l.longValue() & r.longValue()) : (Object) (l.intValue() & r.intValue());
    }

    public static Object bitOr(Object left, Object right) {
        if (left instanceof Boolean l && right instanceof Boolean r) {return l | r;}
        Number l = bits(left, "use '|' on");
        Number r = bits(right, "use '|' on");
        if (l instanceof BigInteger || r instanceof BigInteger) {return toBigInteger(l).or(toBigInteger(r));}
        return l instanceof Long || r instanceof Long ? (Object) (l.longValue() | r.longValue()) : (Object) (l.intValue() | r.intValue());
    }

    public static Object bitXor(Object left, Object right) {
        if (left instanceof Boolean l && right instanceof Boolean r) {return l ^ r;}
        Number l = bits(left, "use '^' on");
        Number r = bits(right, "use '^' on");
        if (l instanceof BigInteger || r instanceof BigInteger) {return toBigInteger(l).xor(toBigInteger(r));}
        return l instanceof Long || r instanceof Long ? (Object) (l.longValue() ^ r.longValue()) : (Object) (l.intValue() ^ r.intValue());
    }

    private static Number bits(Object value, String action) {
        return value instanceof BigInteger big ? big : integral(value, action);
    }

    private static Number integral(Object value, String action) {
        if (value == null) {throw new NullPointerException("Cannot " + action + " null");}
        Number number = value instanceof BigInteger distance && action.equals("shift by") ? distance.intValue() : asNumber(value);
        if (number instanceof Long || number != null && isIntWidth(number)) {return number;}
        throw new ArithmeticException("Cannot " + action + " " + typeName(value));
    }

    private static int intValue(Object value) {
        return asNumber(value).intValue();
    }

    /**
     * Converts for a plain assignment. A number that the type cannot hold is rejected.
     *
     * @param type the declared type of the variable
     */
    public static Object assign(Object value, Class<?> type) {
        return Conversions.assign(value, type);
    }

    /** Converts as a cast does, by which a number may lose precision. */
    public static Object cast(Object value, Class<?> type) {
        return Conversions.cast(value, type);
    }

    /** A number, or the code of a character, or null for anything else. */
    static Number asNumber(Object value) {
        if (value instanceof Character c) {return (int) c;}
        return value instanceof Number n ? n : null;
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
        Number number = asNumber(val);
        if (number != null && isIntWidth(number)) {return -number.intValue();}
        throw new ArithmeticException("Cannot negate: " + val);
    }

    public static boolean equal(Object left, Object right) {
        return intEquals(left, right);
    }

    static boolean intEquals(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return li.intValue() == ri.intValue();}
        if (left == right) {return true;}
        if (left == null || right == null) {return false;}
        if (left instanceof Character c && right instanceof String s) {return s.equals(c.toString());}
        if (left instanceof String s && right instanceof Character c) {return s.equals(c.toString());}
        if (!(left instanceof Character && right instanceof Character)
            && asNumber(left) != null && asNumber(right) != null) {
            return compareNumbers(asNumber(left), asNumber(right)) == EQUAL;
        }
        if (left instanceof Number number && right instanceof String text) {return equalsText(number, text);}
        if (left instanceof String text && right instanceof Number number) {return equalsText(number, text);}
        return left.equals(right);
    }

    private static boolean equalsText(Number number, String text) {
        try {
            return compareNumbers(number, new BigDecimal(text)) == EQUAL;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Compares with an order operator. As in compiled mode, the result is false if either value is null. */
    public static boolean relational(Object left, String op, Object right) {
        if (left == null || right == null) {return false;}
        int result = intCompare(left, right);
        if (result == UNORDERED) {return false;}
        return switch (op) {
            case "<" -> result < 0;
            case ">" -> result > 0;
            case "<=" -> result <= 0;
            case ">=" -> result >= 0;
            default -> throw new IllegalArgumentException("Not an order operator: " + op);
        };
    }

    static int intCompare(Object left, Object right) {
        if (left instanceof Integer li && right instanceof Integer ri) {return Integer.compare(li, ri);}
        if (left instanceof Long ll && right instanceof Long rl) {return Long.compare(ll, rl);}
        if (asNumber(left) != null && asNumber(right) != null) {
            return compareNumbers(asNumber(left), asNumber(right));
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

    private static final int EQUAL     = 0;
    private static final int UNORDERED = Integer.MIN_VALUE; // one of the numbers is NaN

    /** The type in which two numbers are combined, as in compiled mode. */
    private enum Lane {INT, LONG, FLOAT, DOUBLE, BIG_INTEGER, BIG_DECIMAL}

    private static Lane laneOf(Number l, Number r) {
        if (l instanceof BigDecimal || r instanceof BigDecimal) {return Lane.BIG_DECIMAL;}
        boolean isFraction = l instanceof Double || r instanceof Double || l instanceof Float || r instanceof Float;
        if (l instanceof BigInteger || r instanceof BigInteger) {return isFraction ? Lane.BIG_DECIMAL : Lane.BIG_INTEGER;}
        if (isFraction) {return l instanceof Double || r instanceof Double ? Lane.DOUBLE : Lane.FLOAT;}
        return l instanceof Long || r instanceof Long ? Lane.LONG : Lane.INT;
    }

    private static int compareNumbers(Number l, Number r) {
        Lane lane = laneOf(l, r);
        if (lane == Lane.BIG_DECIMAL && (isNotFinite(l) || isNotFinite(r))) {lane = Lane.DOUBLE;}
        return switch (lane) {
            case INT -> Integer.compare(l.intValue(), r.intValue());
            case LONG -> Long.compare(l.longValue(), r.longValue());
            case FLOAT -> compareDoubles(l.floatValue(), r.floatValue());
            case DOUBLE -> compareDoubles(l.doubleValue(), r.doubleValue());
            case BIG_INTEGER -> toBigInteger(l).compareTo(toBigInteger(r));
            case BIG_DECIMAL -> toBigDecimal(l).compareTo(toBigDecimal(r));
        };
    }

    /** As the operators do, and not as {@link Double#compare}: 0.0 equals -0.0, and nothing equals NaN. */
    private static int compareDoubles(double l, double r) {
        if (l == r) {return EQUAL;}
        return l < r ? -1 : l > r ? 1 : UNORDERED;
    }

    private static boolean isNotFinite(Number n) {
        return (n instanceof Double || n instanceof Float) && !Double.isFinite(n.doubleValue());
    }

    private static Object numericOpSlow(Object left, Object right, Op op) {
        if (left == null || right == null) {
            throw new NullPointerException("Cannot perform arithmetic on " + typeName(left) + " and " + typeName(right));
        }
        Number l = asNumber(left);
        Number r = asNumber(right);
        if (l == null || r == null) {
            throw new ArithmeticException(
                    "Cannot perform arithmetic on " + typeName(left) + " and " + typeName(right));
        }
        return switch (laneOf(l, r)) {
            case INT -> intOp(l.intValue(), r.intValue(), op);
            case LONG -> longOp(l.longValue(), r.longValue(), op);
            case FLOAT -> floatOp(l.floatValue(), r.floatValue(), op);
            case DOUBLE -> doubleOp(l.doubleValue(), r.doubleValue(), op);
            case BIG_INTEGER -> {
                BigInteger bl = toBigInteger(l);
                BigInteger br = toBigInteger(r);
                yield switch (op) {
                    case ADD -> bl.add(br);
                    case SUBTRACT -> bl.subtract(br);
                    case MULTIPLY -> bl.multiply(br);
                    case DIVIDE -> bl.divide(br);
                    case MODULO -> bl.remainder(br);
                };
            }
            case BIG_DECIMAL -> {
                BigDecimal bl = toBigDecimal(l);
                BigDecimal br = toBigDecimal(r);
                yield switch (op) {
                    case ADD -> bl.add(br, MathContext.DECIMAL128);
                    case SUBTRACT -> bl.subtract(br, MathContext.DECIMAL128);
                    case MULTIPLY -> bl.multiply(br, MathContext.DECIMAL128);
                    case DIVIDE -> bl.divide(br, MathContext.DECIMAL128);
                    case MODULO -> bl.remainder(br, MathContext.DECIMAL128);
                };
            }
        };
    }

    private static Object floatOp(float l, float r, Op op) {
        return switch (op) {
            case ADD -> l + r;
            case SUBTRACT -> l - r;
            case MULTIPLY -> l * r;
            case DIVIDE -> l / r;
            case MODULO -> l % r;
        };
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

    static BigDecimal toBigDecimal(Number n) {
        if (n instanceof BigDecimal bd) {return bd;}
        if (n instanceof BigInteger bi) {return new BigDecimal(bi);}
        if (n instanceof Double || n instanceof Float) {return BigDecimal.valueOf(n.doubleValue());}
        return BigDecimal.valueOf(n.longValue());
    }

    static BigInteger toBigInteger(Number n) {
        if (n instanceof BigInteger bi) {return bi;}
        return BigInteger.valueOf(n.longValue());
    }

    static String typeName(Object o) {
        return o == null ? "null" : o.getClass().getSimpleName();
    }
}
