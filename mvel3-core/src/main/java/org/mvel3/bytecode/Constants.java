package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Type;

import static org.mvel3.bytecode.JvmTypes.isPrimitive;
import static org.mvel3.bytecode.JvmTypes.isString;

/**
 * Evaluates constant expressions (JLS 15.29). Whether an expression is constant decides more than speed: an
 * int constant can be assigned to a byte, {@code while (1 < 2)} has no end, and in {@code c ? 'a' : 0} the
 * zero is a char.
 */
final class Constants {

    private Constants() {
    }

    /** The value of an expression as a constant of its type, or null if it is not a constant. */
    static Ir.Const of(Ir.Expr e) {
        if (e instanceof Ir.Const) {
            Ir.Const c = (Ir.Const) e;
            return c.value != null && (isPrimitive(c.type) || isString(c.type)) ? c : null;
        }
        if (e instanceof Ir.LocalLoad) {
            return ((Ir.LocalLoad) e).local.constant;
        }
        if (e instanceof Ir.Cast) {
            Ir.Const c = of(((Ir.Cast) e).operand);
            return c == null || !isPrimitive(c.type) || !isPrimitive(e.type) || isBoolean(c.type) != isBoolean(e.type)
                   ? null : new Ir.Const(convert(c.value, e.type), e.type);
        }
        if (e instanceof Ir.Unary) {
            Ir.Const c = of(((Ir.Unary) e).operand);
            return c == null ? null : unary(((Ir.Unary) e).op, c.value, e.type);
        }
        if (e instanceof Ir.Binary) {
            Ir.Binary b = (Ir.Binary) e;
            Ir.Const l = of(b.left);
            Ir.Const r = of(b.right);
            Object v = l == null || r == null ? null : binary(b.op, l.value, r.value);
            return v == null ? null : new Ir.Const(v, e.type);
        }
        if (e instanceof Ir.Compare) {
            Ir.Compare c = (Ir.Compare) e;
            Ir.Const l = of(c.left);
            Ir.Const r = of(c.right);
            return l == null || r == null || !isPrimitive(l.type) || !isPrimitive(r.type) ? null : bool(compare(c.op, l.value, r.value));
        }
        if (e instanceof Ir.Not) {
            Ir.Const c = of(((Ir.Not) e).operand);
            return c == null ? null : bool(!isTrue(c));
        }
        if (e instanceof Ir.And) {
            Ir.Const l = of(((Ir.And) e).left);
            Ir.Const r = of(((Ir.And) e).right);
            return l == null || r == null ? null : bool(isTrue(l) && isTrue(r));
        }
        if (e instanceof Ir.Or) {
            Ir.Const l = of(((Ir.Or) e).left);
            Ir.Const r = of(((Ir.Or) e).right);
            return l == null || r == null ? null : bool(isTrue(l) || isTrue(r));
        }
        if (e instanceof Ir.Conditional) {
            Ir.Conditional c = (Ir.Conditional) e;
            Ir.Const condition = of(c.condition);
            Ir.Const a = of(c.whenTrue);
            Ir.Const b = of(c.whenFalse);
            return condition == null || a == null || b == null ? null : isTrue(condition) ? a : b;
        }
        if (e instanceof Ir.Concat) {
            StringBuilder text = new StringBuilder();
            for (Ir.Expr part : ((Ir.Concat) e).parts) {
                Ir.Const c = of(part);
                if (c == null) {
                    return null;
                }
                text.append(text(c));
            }
            return new Ir.Const(text.toString(), e.type);
        }
        return null;
    }

    /**
     * Whether an expression may be a constant to javac although {@link #of} cannot tell its value: it reads a
     * static final field, which is a constant if the class that declares it gave it one.
     */
    static boolean isPossible(Ir.Expr e) {
        return of(e) == null && possible(e);
    }

    private static boolean possible(Ir.Expr e) {
        if (of(e) != null) {
            return true;
        }
        if (e instanceof Ir.FieldLoad) {
            return ((Ir.FieldLoad) e).mayBeConstant;
        }
        if (e instanceof Ir.Cast) {
            return (isPrimitive(e.type) || isString(e.type)) && possible(((Ir.Cast) e).operand);
        }
        if (e instanceof Ir.Unary) {
            return possible(((Ir.Unary) e).operand);
        }
        if (e instanceof Ir.Binary) {
            return possible(((Ir.Binary) e).left) && possible(((Ir.Binary) e).right);
        }
        if (e instanceof Ir.Compare) {
            return possible(((Ir.Compare) e).left) && possible(((Ir.Compare) e).right);
        }
        if (e instanceof Ir.Not) {
            return possible(((Ir.Not) e).operand);
        }
        if (e instanceof Ir.And) {
            return possible(((Ir.And) e).left) && possible(((Ir.And) e).right);
        }
        if (e instanceof Ir.Or) {
            return possible(((Ir.Or) e).left) && possible(((Ir.Or) e).right);
        }
        if (e instanceof Ir.Conditional) {
            Ir.Conditional c = (Ir.Conditional) e;
            return possible(c.condition) && possible(c.whenTrue) && possible(c.whenFalse);
        }
        return e instanceof Ir.Concat && ((Ir.Concat) e).parts.stream().allMatch(Constants::possible);
    }

    static boolean isTrue(Ir.Const c) {
        return c != null && isBoolean(c.type) && Integer.valueOf(1).equals(c.value);
    }

    static boolean isFalse(Ir.Const c) {
        return c != null && isBoolean(c.type) && Integer.valueOf(0).equals(c.value);
    }

    private static boolean isBoolean(Type t) {
        return t.getSort() == Type.BOOLEAN;
    }

    private static Ir.Const bool(boolean value) {
        return new Ir.Const(value ? 1 : 0, Type.BOOLEAN_TYPE);
    }

    /** A constant as it appears in a string. */
    private static String text(Ir.Const c) {
        switch (c.type.getSort()) {
            case Type.BOOLEAN: return String.valueOf(isTrue(c));
            case Type.CHAR: return String.valueOf((char) (int) (Integer) c.value);
            default: return String.valueOf(c.value);
        }
    }

    /** A number as another primitive type has it; byte, short and char are kept as an Integer. */
    static Object convert(Object value, Type to) {
        Number n = (Number) value;
        boolean floating = n instanceof Float || n instanceof Double;
        // A floating point number becomes a byte, short or char by way of int (JLS 5.1.3).
        int asInt = floating ? (int) n.doubleValue() : (int) n.longValue();
        switch (to.getSort()) {
            case Type.BYTE: return (int) (byte) asInt;
            case Type.SHORT: return (int) (short) asInt;
            case Type.CHAR: return (int) (char) asInt;
            case Type.INT: return asInt;
            case Type.LONG: return floating ? (long) n.doubleValue() : n.longValue();
            // straight from a long: by way of a double it would be rounded twice
            case Type.FLOAT: return floating ? (float) n.doubleValue() : (float) n.longValue();
            case Type.DOUBLE: return floating ? n.doubleValue() : (double) n.longValue();
            default: return value;
        }
    }

    private static Ir.Const unary(Ir.UnaryOp op, Object v, Type type) {
        Object result;
        if (op == Ir.UnaryOp.NEG) {
            result = v instanceof Integer ? (Object) (-(Integer) v) : v instanceof Long ? (Object) (-(Long) v)
                   : v instanceof Float ? (Object) (-(Float) v) : (Object) (-(Double) v);
        } else {
            result = v instanceof Integer ? (Object) (~(Integer) v) : (Object) (~(Long) v);
        }
        return new Ir.Const(result, type);
    }

    /** Both operands have the type of the operation, except that the right one of a shift is an int. Null for a division by zero. */
    private static Object binary(Ir.BinaryOp op, Object l, Object r) {
        if (l instanceof Integer) {
            int a = (Integer) l;
            int b = (Integer) r;
            switch (op) {
                case ADD: return a + b;
                case SUB: return a - b;
                case MUL: return a * b;
                case DIV: return b == 0 ? null : (Object) (a / b);
                case REM: return b == 0 ? null : (Object) (a % b);
                case AND: return a & b;
                case OR: return a | b;
                case XOR: return a ^ b;
                case SHL: return a << b;
                case SHR: return a >> b;
                default: return a >>> b;
            }
        }
        if (l instanceof Long) {
            long a = (Long) l;
            long b = ((Number) r).longValue();
            switch (op) {
                case ADD: return a + b;
                case SUB: return a - b;
                case MUL: return a * b;
                case DIV: return b == 0 ? null : (Object) (a / b);
                case REM: return b == 0 ? null : (Object) (a % b);
                case AND: return a & b;
                case OR: return a | b;
                case XOR: return a ^ b;
                case SHL: return a << b;
                case SHR: return a >> b;
                default: return a >>> b;
            }
        }
        if (l instanceof Float) {
            float a = (Float) l;
            float b = (Float) r;
            switch (op) {
                case ADD: return a + b;
                case SUB: return a - b;
                case MUL: return a * b;
                case DIV: return a / b;
                case REM: return a % b;
                default: return null;
            }
        }
        double a = (Double) l;
        double b = (Double) r;
        switch (op) {
            case ADD: return a + b;
            case SUB: return a - b;
            case MUL: return a * b;
            case DIV: return a / b;
            case REM: return a % b;
            default: return null;
        }
    }

    private static boolean compare(Ir.CompareOp op, Object l, Object r) {
        if (l instanceof Float || l instanceof Double) {
            double a = ((Number) l).doubleValue();
            double b = ((Number) r).doubleValue();
            switch (op) {
                case EQ: return a == b;
                case NE: return a != b;
                case LT: return a < b;
                case LE: return a <= b;
                case GT: return a > b;
                default: return a >= b;
            }
        }
        long a = ((Number) l).longValue();
        long b = ((Number) r).longValue();
        switch (op) {
            case EQ: return a == b;
            case NE: return a != b;
            case LT: return a < b;
            case LE: return a <= b;
            case GT: return a > b;
            default: return a >= b;
        }
    }
}
