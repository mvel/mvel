package org.mvel3.interpreter;

/**
 * The argument of a method call together with the type that it has in the script. Java selects between overloaded
 * methods by that type, and not by the class of the value: with <code>Object o = "a"</code>, <code>print(o)</code>
 * is <code>print(Object)</code>, and <code>list.remove(i)</code> depends on whether i is an int or an Integer.
 *
 * @param type void.class for the literal null
 */
record TypedArgument(Object value, Class<?> type) {

    static Object of(Object value, Class<?> type) {
        return type == null || value != null && type == value.getClass() && !MethodInvoker.isBox(type) ? value : new TypedArgument(value, type);
    }

    static Object valueOf(Object argument) {
        return argument instanceof TypedArgument typed ? typed.value : argument;
    }

    static Object[] valuesOf(Object[] arguments) {
        Object[] result = new Object[arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            result[i] = valueOf(arguments[i]);
        }
        return result;
    }
}
