package org.mvel3.interpreter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Date;

/**
 * Converts values to the declared type of the variable that they are assigned to, as compiled mode does.
 */
final class Conversions {

    private Conversions() {
    }

    /** Converts for a plain assignment to a type that may have type arguments. */
    static Object assign(Object value, java.lang.reflect.Type type) {
        return assign(type == null ? value : MethodInvoker.asFunctional(value, type), FunctionalTypes.rawClass(type));
    }

    /**
     * Converts for a plain assignment. A number that the type cannot hold is rejected.
     *
     * @param type the declared type, or null if it is not known
     */
    static Object assign(Object value, Class<?> type) {
        if (type == null) {return value;}
        if (value == null) {
            if (type.isPrimitive()) {
                throw new NullPointerException("Cannot assign null to " + type.getName());
            }
            return null;
        }
        Class<?> boxed = MethodInvoker.boxType(type);
        if (boxed.isInstance(value)) {return value;}
        if (value instanceof String text && isNumeric(boxed) && boxed != Character.class) {return parse(text, boxed);}
        Number number = ArithmeticOps.asNumber(value);
        if (number == null || !isNumeric(boxed)) {
            Object converted = argument(value, type);
            if (!boxed.isInstance(converted)) {
                throw new ClassCastException("Cannot assign a value of type " + value.getClass().getTypeName() + " to " + type.getTypeName());
            }
            return converted;
        }
        Object converted = convert(number, boxed);
        boolean rounds = boxed == Double.class || boxed == Float.class;
        if (!rounds && exact(ArithmeticOps.asNumber(converted)).compareTo(exact(number)) != 0) {
            throw new IllegalArgumentException("Cannot assign " + value + " to " + type.getSimpleName()
                                               + ", which cannot hold it");
        }
        return converted;
    }

    /**
     * Converts as a cast does. A number may lose precision.
     *
     * @return the converted value, or the value itself if it is not a number or the type is not numeric
     */
    static Object cast(Object value, Class<?> type) {
        if (type == null || value == null) {return value;}
        Class<?> boxed  = MethodInvoker.boxType(type);
        Number   number = ArithmeticOps.asNumber(value);
        return boxed.isInstance(value) || number == null || !isNumeric(boxed)
               ? MethodInvoker.asFunctional(value, type)
               : convert(number, boxed);
    }

    /** The right side of a compound assignment to a variable: a number in a String counts as one, as when assigning. */
    static Object operand(Object value, Class<?> variableType) {
        if (variableType == null || !(value instanceof String text)) {return value;}
        Class<?> boxed = MethodInvoker.boxType(variableType);
        return isNumeric(boxed) && boxed != Character.class ? parse(text, boxed) : value;
    }

    /**
     * Converts a value to the type of the parameter or property that it is for. These are the conversions that
     * CoerceRewriter puts into compiled rules.
     *
     * @return the converted value, or the value itself if there is no such conversion
     */
    static Object argument(Object value, Class<?> type) {
        value = MethodInvoker.asFunctional(value, type);
        Class<?> boxed = MethodInvoker.boxType(type);
        if (value == null || boxed.isInstance(value)) {return value;}
        if (value instanceof String text) {
            if (boxed == Character.class) {return text.length() == 1 ? text.charAt(0) : value;}
            return isNumeric(boxed) ? parse(text, boxed) : value;
        }
        if (value instanceof Date date && boxed == Long.class) {return date.getTime();}
        Number number = ArithmeticOps.asNumber(value);
        if (number == null) {return value;}
        if (boxed == String.class) {return value.toString();}
        if (boxed == Date.class && (number instanceof Integer || number instanceof Long || number instanceof Short || number instanceof Byte)) {
            return new Date(number.longValue());
        }
        return isNumeric(boxed) ? convert(number, boxed) : value;
    }

    private static Object parse(String text, Class<?> boxed) {
        if (boxed == Integer.class) {return Integer.valueOf(text);}
        if (boxed == Long.class) {return Long.valueOf(text);}
        if (boxed == Double.class) {return Double.valueOf(text);}
        if (boxed == Float.class) {return Float.valueOf(text);}
        if (boxed == Short.class) {return Short.valueOf(text);}
        if (boxed == Byte.class) {return Byte.valueOf(text);}
        return boxed == BigDecimal.class ? new BigDecimal(text) : new BigInteger(text);
    }

    private static boolean isNumeric(Class<?> boxed) {
        return boxed == Character.class || boxed == Integer.class || boxed == Long.class || boxed == Double.class
               || boxed == Float.class || boxed == Short.class || boxed == Byte.class
               || boxed == BigDecimal.class || boxed == BigInteger.class;
    }

    private static Object convert(Number number, Class<?> boxed) {
        if (boxed == Character.class) {return (char) number.intValue();}
        if (boxed == Integer.class) {return number.intValue();}
        if (boxed == Long.class) {return number.longValue();}
        if (boxed == Double.class) {return number.doubleValue();}
        if (boxed == Float.class) {return number.floatValue();}
        if (boxed == Short.class) {return number.shortValue();}
        if (boxed == Byte.class) {return number.byteValue();}
        if (boxed == BigDecimal.class) {return ArithmeticOps.toBigDecimal(number);}
        return ArithmeticOps.toBigInteger(number);
    }

    private static BigDecimal exact(Number number) {
        if (number instanceof Double || number instanceof Float) {
            double d = number.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new IllegalArgumentException("Cannot assign " + number + " to an integer type");
            }
        }
        return ArithmeticOps.toBigDecimal(number);
    }
}
