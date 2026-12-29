package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptFunctionsTest {

    private final Values values = ValuesTest.values(Limits.DEFAULT);

    /** Each default and static method of {@code java.util.function} against ours, with functions that write down who is called with what. */
    @Test
    void functionsBehaveAsInJava() throws Exception {
        int checked = 0;
        for (Method ours : ScriptFunctions.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(ours.getModifiers()) || ours.getName().equals("predicateIsEqual")) {continue;}
            for (int variant = 0; variant < 8; variant++) {
                List<Object> ourLog  = new ArrayList<>();
                List<Object> javaLog = new ArrayList<>();
                Object       our     = ours.invoke(null, arguments(ours, 1, ourLog, variant, values));
                Object       java    = inJava(ours, arguments(ours, 1, javaLog, variant, null));
                assertThat(call(our, ours.getReturnType(), 5)).as("%s", ours).isEqualTo(call(java, ours.getReturnType(), 5));
                assertThat(ourLog).as("%s", ours).isEqualTo(javaLog);
                assertThat(our).isInstanceOf(ScriptMade.class);
                checked++;
            }
        }
        assertThat(checked).isEqualTo(8 * 37);
    }

    private static Object[] arguments(Method ours, int from, List<Object> log, int variant, Values values) {
        Class<?>[]   types  = ours.getParameterTypes();
        List<Object> result = new ArrayList<>();
        if (values != null) {result.add(values);}
        for (int i = from; i < types.length; i++) {result.add(logs(types[i], i, log, variant));}
        return result.toArray();
    }

    /** Gives another number for each argument, and yes or no as the bits of the variant say. */
    private static Object logs(Class<?> type, int number, List<Object> log, int variant) {
        return Proxy.newProxyInstance(ScriptFunctionsTest.class.getClassLoader(), new Class<?>[] {type, ScriptMade.class}, (proxy, method, arguments) -> {
            if (method.isDefault()) {return InvocationHandler.invokeDefault(proxy, method, arguments);}
            log.add(number + " " + Arrays.toString(arguments));
            Class<?> result = method.getReturnType();
            if (result == boolean.class) {return (variant >> number - 1 & 1) == 1;}
            int sum = number + variant;
            for (Object argument : arguments) {sum += 10 * ((Number) argument).intValue();}
            return result == void.class ? null : type == Comparator.class ? variant - 3 : result == long.class ? (Object) (long) sum : result == double.class ? (Object) (double) sum : (Object) sum;
        });
    }

    private static Object inJava(Method ours, Object[] arguments) throws Exception {
        Class<?>[] types = ours.getParameterTypes();
        for (String type : List.of("function", "unaryOperator", "binaryOperator", "predicate", "intUnaryOperator", "longUnaryOperator", "doubleUnaryOperator")) {
            if (ours.getName().startsWith(type) && ours.getName().length() > type.length()) {
                Class<?> owner = Class.forName("java.util.function." + Character.toUpperCase(type.charAt(0)) + type.substring(1));
                String   name  = ours.getName().substring(type.length());
                return owner.getMethod(Character.toLowerCase(name.charAt(0)) + name.substring(1), Arrays.copyOfRange(types, 1, types.length)).invoke(null, arguments);
            }
        }
        Method method = types[1].getMethod(ours.getName(), Arrays.copyOfRange(types, 2, types.length));
        return method.invoke(arguments[0], Arrays.copyOfRange(arguments, 1, arguments.length));
    }

    private static Object call(Object function, Class<?> type, int argument) throws Exception {
        for (Method method : type.getMethods()) {
            if (!Modifier.isAbstract(method.getModifiers())) {continue;}
            Object[] arguments = new Object[method.getParameterCount()];
            for (int i = 0; i < arguments.length; i++) {
                Class<?> parameter = method.getParameterTypes()[i];
                arguments[i] = parameter == long.class ? (Object) (long) (argument + i) : parameter == double.class ? (Object) (double) (argument + i) : (Object) (argument + i);
            }
            try {
                return method.invoke(function, arguments);
            } catch (InvocationTargetException e) {
                return e.getCause().getClass();
            }
        }
        throw new AssertionError(type);
    }

    @Test
    void isEqualComparesValues() {
        Predicate<Object> isOne = ScriptFunctions.predicateIsEqual(values, ScriptCollections.listOf(values, 1));
        assertThat(isOne.test(ScriptCollections.listOf(values, 1))).isTrue();
        assertThat(isOne.test(1)).isFalse();
        assertThat(ScriptFunctions.predicateIsEqual(values, null).test(null)).isTrue();
        assertThatThrownBy(() -> ScriptFunctions.predicateIsEqual(values, new ValuesTest.Host("a")).test(new ValuesTest.Host("a"))).isInstanceOf(SecurityException.class);
    }

    @Test
    void twiceAsMuchEachTimeEnds() {
        Function<Object, Object> f = ScriptFunctions.functionIdentity(values);
        for (int i = 0; i < 33; i++) {f = ScriptFunctions.andThen(values, f, f);}
        Function<Object, Object> last = f;
        MeterTest.assertOver(Limit.STEPS, () -> last.apply(1));
    }

    @Test
    void aLongChainEndsAtTheDepth() {
        Predicate<Object> p = Made.predicate(x -> true);
        for (int i = 0; i < 100_000; i++) {p = i % 2 == 0 ? ScriptFunctions.negate(values, p) : ScriptFunctions.and(values, p, p);}
        Predicate<Object> last = p;
        MeterTest.assertOver(Limit.DEPTH, () -> last.test(1));
    }

    @Test
    void functionsOfTheHostAreRefused() {
        Function<Object, Object>           host  = x -> {throw new AssertionError("code of the host was called");};
        Function<Object, Object>           made  = Made.function(x -> x);
        Comparator<Object>                 order = (l, r) -> {throw new AssertionError("code of the host was called");};
        BiFunction<Object, Object, Object> two   = (a, b) -> {throw new AssertionError("code of the host was called");};
        BiPredicate<Object, Object>        both  = (a, b) -> {throw new AssertionError("code of the host was called");};
        for (Runnable code : List.<Runnable>of(() -> ScriptFunctions.andThen(values, made, host), () -> ScriptFunctions.andThen(values, host, made), () -> ScriptFunctions.compose(values, made, host),
                                               () -> ScriptFunctions.andThen(values, two, made), () -> ScriptFunctions.binaryOperatorMinBy(values, order), () -> ScriptFunctions.negate(values, both),
                                               () -> ScriptFunctions.predicateNot(values, Objects::isNull))) {
            assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
        }
        assertThatThrownBy(() -> ScriptFunctions.andThen(values, made, null)).isInstanceOf(NullPointerException.class);
        BinaryOperator<Integer> least = ScriptFunctions.binaryOperatorMinBy(values, ScriptComparators.<Integer>naturalOrder(values));
        assertThat(least.apply(2, 1)).isEqualTo(1);
    }
}
