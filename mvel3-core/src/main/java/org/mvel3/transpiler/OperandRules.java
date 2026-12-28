package org.mvel3.transpiler;

import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import org.mvel3.util.ScalarTypeInfo;

import java.lang.constant.Constable;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which types an operator takes. Both modes ask it, so that they refuse the same code. It follows Java, with what MVEL
 * adds: big numbers, a number and a text can be equal, <code>&lt;</code> takes anything that is {@link Comparable},
 * and a class can have the methods of an operator, such as <code>add</code> for <code>+</code>.
 * <p>
 * The element of a <code>List</code> without a type is accepted next to a number, as what it is is only known when the
 * code runs. A variable that is declared as Object is not, as in Java.
 */
public final class OperandRules {

    /** Stands for the type of the literal null. */
    public static final class Null {private Null() {}}

    /** Stands for the type of an element of a <code>List</code> without a type, and of what is calculated with it. */
    public static final class Any {private Any() {}}

    /** Stands for a type that the script declares. */
    public static final class Declared {private Declared() {}}

    private enum Kind {
        BOOLEAN, NUMBER, TEXT,
        /** It is only known when the code runs. */
        ANY,
        /** A type such as Object, whose values can be numbers. */
        OBJECT,
        NULL,
        /** A type for which none of the above holds. */
        OTHER,
        /** Nothing is known about the type. */
        UNKNOWN
    }

    private static final Set<Class<?>> FRACTIONS = Set.of(float.class, Float.class, double.class, Double.class, BigDecimal.class);
    private static final Set<Class<?>> OBJECT_TYPES = Set.of(Object.class, Comparable.class, java.io.Serializable.class, Constable.class);

    /** The methods with which a class takes part in an operator. */
    static final Map<BinaryExpr.Operator, List<String>> METHODS = Map.of(
            BinaryExpr.Operator.PLUS, List.of("add", "shift"),
            BinaryExpr.Operator.MINUS, List.of("subtract", "unshift", "distance"),
            BinaryExpr.Operator.MULTIPLY, List.of("multiply", "multiplyBy"),
            BinaryExpr.Operator.DIVIDE, List.of("divideBy", "divide"),
            BinaryExpr.Operator.AND, List.of("and"),
            BinaryExpr.Operator.OR, List.of("or"));

    private OperandRules() {}

    /**
     * @param left  the type of the left side, {@link Null}, or null if it is not known
     * @param right the type of the right side, in the same way
     * @return why the operator cannot be used on them, or null if it can, or if that is not known
     */
    public static String problem(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        return switch (operator) {
            case EQUALS, NOT_EQUALS -> canBeEqual(left, right) ? null : "Incomparable types: " + name(left) + " and " + name(right);
            case LESS, LESS_EQUALS, GREATER, GREATER_EQUALS -> hasOrder(left, right) ? null : bad(operator, left, right);
            case PLUS, MINUS, MULTIPLY, DIVIDE, REMAINDER -> canCalculate(operator, left, right) ? null : bad(operator, left, right);
            case BINARY_AND, BINARY_OR, XOR -> hasBits(operator, left, right) ? null : bad(operator, left, right);
            case LEFT_SHIFT, SIGNED_RIGHT_SHIFT, UNSIGNED_RIGHT_SHIFT ->
                    isIntegral(left) && isIntegral(right) && !(operator == BinaryExpr.Operator.UNSIGNED_RIGHT_SHIFT && left == BigInteger.class)
                    ? null : bad(operator, left, right);
            case AND, OR -> isCondition(operator, left, right) ? null : bad(operator, left, right);
            default -> null;
        };
    }

    /**
     * The same for a compound assignment, whose result also has to fit the variable. A text counts as a number if the
     * variable is one, as it does when it is assigned.
     */
    public static String compoundProblem(BinaryExpr.Operator operator, Class<?> target, Class<?> value) {
        Kind kind = kindOf(target);
        if (kindOf(value) == Kind.TEXT && kind != Kind.TEXT) {
            if (kind == Kind.NUMBER) {return problem(operator, target, target) == null ? null : bad(operator, target, value);}
            if (kind == Kind.BOOLEAN || kind == Kind.OTHER && !hasMethods(operator, target)) {
                return bad(operator, target, value);
            }
        }
        if (kind == Kind.OTHER && Enum.class.isAssignableFrom(target)) {return bad(operator, target, value);} // a | b is a set, and no constant
        return problem(operator, target, value);
    }

    /** @return why the operator cannot be used on a value of the type, or null */
    public static String problem(UnaryExpr.Operator operator, Class<?> type) {
        Kind kind = kindOf(type);
        boolean isAllowed = kind == Kind.UNKNOWN || switch (operator) {
            case LOGICAL_COMPLEMENT -> kind == Kind.BOOLEAN || isCustom(type);
            case BITWISE_COMPLEMENT -> kind == Kind.NUMBER && isIntegral(type) && type != Number.class;
            default -> kind == Kind.NUMBER || kind == Kind.ANY;
        };
        return isAllowed ? null : "Bad operand type for " + operator.asString() + ": " + name(type);
    }

    /** The same for <code>left ** right</code>. */
    public static String powerProblem(Class<?> left, Class<?> right) {
        return isNumeric(kindOf(left)) && isNumeric(kindOf(right)) ? null : "Bad operand types for **: " + name(left) + " and " + name(right);
    }

    /** The same for <code>left..right</code>. */
    public static String rangeProblem(Class<?> left, Class<?> right) {
        return hasOrder(left, right) ? null : "Bad operand types for ..: " + name(left) + " and " + name(right);
    }

    /** @return why a value of the type cannot be a condition, or null */
    public static String conditionProblem(Class<?> type) {
        Kind kind = kindOf(type);
        return kind == Kind.BOOLEAN || kind == Kind.UNKNOWN ? null : name(type) + " cannot be converted to boolean";
    }

    private static boolean canBeEqual(Class<?> left, Class<?> right) {
        Kind l = kindOf(left);
        Kind r = kindOf(right);
        if (left == Declared.class && isPlain(r) || right == Declared.class && isPlain(l)) {return false;}
        if (l == Kind.UNKNOWN || r == Kind.UNKNOWN) {return true;}
        if (l == Kind.NULL || r == Kind.NULL) {return !left.isPrimitive() && !right.isPrimitive();}
        if (isOpen(l) || isOpen(r)) {return true;}
        if (l == Kind.BOOLEAN || r == Kind.BOOLEAN) {return l == r;}
        if (l == Kind.NUMBER || r == Kind.NUMBER) {
            return (l == Kind.NUMBER || l == Kind.TEXT) && (r == Kind.NUMBER || r == Kind.TEXT)
                   || hasNumber(left) || hasNumber(right);
        }
        return canBeSame(left, right) || isCustom(left) && hasMethod(left, "compareTo", right);
    }

    private static boolean hasOrder(Class<?> left, Class<?> right) {
        Kind l = kindOf(left);
        Kind r = kindOf(right);
        if (hasNoOrder(left, l) || hasNoOrder(right, r)) {return false;}
        if (isOpen(l) || isOpen(r)) {return true;}
        if (l == Kind.NUMBER || r == Kind.NUMBER) {return l == r || hasNumber(left) || hasNumber(right);}
        return isOrdered(left) && isOrdered(right) && canBeSame(left, right) || isCustom(left) && hasMethod(left, "compareTo", right);
    }

    private static boolean isOpen(Kind kind) {
        return kind == Kind.UNKNOWN || kind == Kind.ANY || kind == Kind.OBJECT;
    }

    private static boolean isPlain(Kind kind) {
        return kind == Kind.BOOLEAN || kind == Kind.NUMBER || kind == Kind.TEXT;
    }

    private static boolean hasNoOrder(Class<?> type, Kind kind) {
        return kind == Kind.BOOLEAN || kind == Kind.NULL || kind == Kind.OTHER && !isOrdered(type) && !hasNumber(type);
    }

    private static boolean isOrdered(Class<?> type) {
        return Comparable.class.isAssignableFrom(type) || type == CharSequence.class || isCustom(type) && hasMethod(type, "compareTo", null);
    }

    private static boolean canCalculate(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        Kind l = kindOf(left);
        Kind r = kindOf(right);
        if (operator == BinaryExpr.Operator.PLUS && (l == Kind.TEXT || r == Kind.TEXT)) {return true;}
        if (hasMethods(operator, left) || hasMethods(operator, right)) {return true;} // which types they take is seen later
        return isNumeric(l) && isNumeric(r) || mayHaveMethods(l, r);
    }

    static boolean isNumber(Class<?> type) {
        return kindOf(type) == Kind.NUMBER;
    }

    private static boolean isNumeric(Kind kind) {
        return kind == Kind.NUMBER || kind == Kind.ANY || kind == Kind.UNKNOWN;
    }

    private static boolean hasBits(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        Kind l = kindOf(left);
        Kind r = kindOf(right);
        if (l == Kind.BOOLEAN || r == Kind.BOOLEAN) {
            return (l == Kind.BOOLEAN || l == Kind.UNKNOWN) && (r == Kind.BOOLEAN || r == Kind.UNKNOWN);
        }
        if (operator == BinaryExpr.Operator.BINARY_OR && l == Kind.OTHER && Enum.class.isAssignableFrom(left)) {
            return r == Kind.UNKNOWN || left == right;
        }
        if (operator == BinaryExpr.Operator.BINARY_OR && l == Kind.OTHER && left.isAssignableFrom(EnumSet.class)) {
            return r == Kind.UNKNOWN || Enum.class.isAssignableFrom(right);
        }
        return isIntegral(left) && isIntegral(right) || mayHaveMethods(l, r);
    }

    /** Whether one type is not known, so that it may have a method for the operator that takes the other, as in <code>a | b | Color.RED</code>. */
    private static boolean mayHaveMethods(Kind left, Kind right) {
        return left == Kind.UNKNOWN && right == Kind.OTHER || left == Kind.OTHER && right == Kind.UNKNOWN;
    }

    private static boolean isIntegral(Class<?> type) {
        Kind kind = kindOf(type);
        return kind == Kind.UNKNOWN || kind == Kind.ANY || kind == Kind.NUMBER && !FRACTIONS.contains(type);
    }

    private static boolean isCondition(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        if (hasMethods(operator, left)) {return true;}
        Kind l = kindOf(left);
        Kind r = kindOf(right);
        return (l == Kind.BOOLEAN || l == Kind.UNKNOWN) && (r == Kind.BOOLEAN || r == Kind.UNKNOWN);
    }

    private static Kind kindOf(Class<?> type) {
        if (type == null || type == Declared.class) {return Kind.UNKNOWN;}
        if (type == Null.class) {return Kind.NULL;}
        if (type == Any.class) {return Kind.ANY;}
        if (type == boolean.class || type == Boolean.class) {return Kind.BOOLEAN;}
        if (type.isPrimitive() && type != void.class || type == Character.class || Number.class.isAssignableFrom(type) && !isCustom(type)) {
            return Kind.NUMBER;
        }
        if (type == String.class) {return Kind.TEXT;}
        return OBJECT_TYPES.contains(type) ? Kind.OBJECT : Kind.OTHER;
    }

    /** Whether it is a class for which MVEL may have more operators than for those of Java. */
    private static boolean isCustom(Class<?> type) {
        return type != null && type != Null.class && type != Any.class && type != Declared.class && !type.isPrimitive() && !type.isArray() && !type.getName().startsWith("java.");
    }

    /** Whether the class stands for a number, with which its values can be compared. */
    private static boolean hasNumber(Class<?> type) {
        return isCustom(type) && (ScalarTypeInfo.of(type) != null || Number.class.isAssignableFrom(type)
                                  || Arrays.stream(type.getMethods()).anyMatch(
                                          method -> method.getName().equals("toCrisp") && method.getParameterCount() == 0));
    }

    private static boolean hasMethods(BinaryExpr.Operator operator, Class<?> type) {
        List<String> names = METHODS.get(operator);
        return isCustom(type) && names != null && Arrays.stream(type.getMethods()).anyMatch(
                method -> names.contains(method.getName()));
    }

    private static boolean hasMethod(Class<?> type, String name, Class<?> argument) {
        return Arrays.stream(type.getMethods()).anyMatch(
                method -> method.getName().equals(name) && method.getParameterCount() == 1 && !method.isBridge()
                          && method.getDeclaringClass() != Enum.class // which only compares constants of one enum
                          && (argument == null || method.getParameterTypes()[0].isAssignableFrom(argument)));
    }

    /** Whether one object can be of both types (JLS 5.5). */
    static boolean canBeSame(Class<?> left, Class<?> right) {
        if (left.isAssignableFrom(right) || right.isAssignableFrom(left)) {return true;}
        if (left.isArray() && right.isArray()) {
            Class<?> l = left.getComponentType();
            Class<?> r = right.getComponentType();
            return !l.isPrimitive() && !r.isPrimitive() && canBeSame(l, r);
        }
        return left.isInterface() && !isFinal(right) || right.isInterface() && !isFinal(left);
    }

    private static boolean isFinal(Class<?> type) {
        return Modifier.isFinal(type.getModifiers()); // as arrays are
    }

    private static String bad(BinaryExpr.Operator operator, Class<?> left, Class<?> right) {
        return "Bad operand types for " + operator.asString() + ": " + name(left) + " and " + name(right);
    }

    private static String name(Class<?> type) {
        return type == null ? "a value" : type == Null.class ? "null" : type == Any.class ? "Object" : type == Declared.class ? "a type of the script" : type.getSimpleName();
    }
}
