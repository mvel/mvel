package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * What is called for the default and static methods of {@code java.util.function}. What was called on a function has that as its second parameter.
 *
 * <p>Those of the JDK would run functions of the host, and a script could put them inside each other so often that one call never ends. These charge a step and a level of depth each time.
 */
public final class ScriptFunctions {

    private ScriptFunctions() {}

    private static void made(Values values) {
        values.meter.step();
        values.meter.object(3);
    }

    /** Needs an {@code exit} of the meter in a {@code finally}. */
    private static void begin(Values values) {
        values.meter.step();
        values.meter.enter();
    }

    public static <T, R, V> Function<V, R> compose(Values values, Function<T, R> function, Function<? super V, ? extends T> before) {
        ScriptObjects.function(function);
        ScriptObjects.function(before);
        made(values);
        return (Function<V, R> & ScriptMade) x -> {
            begin(values);
            try {
                return function.apply(before.apply(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T, R, V> Function<T, V> andThen(Values values, Function<T, R> function, Function<? super R, ? extends V> after) {
        ScriptObjects.function(function);
        ScriptObjects.function(after);
        made(values);
        return (Function<T, V> & ScriptMade) x -> {
            begin(values);
            try {
                return after.apply(function.apply(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Function<T, T> functionIdentity(Values values) {
        made(values);
        return (Function<T, T> & ScriptMade) x -> x;
    }

    public static <T> UnaryOperator<T> unaryOperatorIdentity(Values values) {
        made(values);
        return (UnaryOperator<T> & ScriptMade) x -> x;
    }

    public static <T, U, R, V> BiFunction<T, U, V> andThen(Values values, BiFunction<T, U, R> function, Function<? super R, ? extends V> after) {
        ScriptObjects.function(function);
        ScriptObjects.function(after);
        made(values);
        return (BiFunction<T, U, V> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return after.apply(function.apply(x, y));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> BinaryOperator<T> binaryOperatorMinBy(Values values, Comparator<? super T> order) {
        ScriptObjects.function(order);
        made(values);
        return (BinaryOperator<T> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return order.compare(x, y) <= 0 ? x : y;
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> BinaryOperator<T> binaryOperatorMaxBy(Values values, Comparator<? super T> order) {
        ScriptObjects.function(order);
        made(values);
        return (BinaryOperator<T> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return order.compare(x, y) >= 0 ? x : y;
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Consumer<T> andThen(Values values, Consumer<T> first, Consumer<? super T> after) {
        ScriptObjects.function(first);
        ScriptObjects.function(after);
        made(values);
        return (Consumer<T> & ScriptMade) x -> {
            begin(values);
            try {
                first.accept(x);
                after.accept(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T, U> BiConsumer<T, U> andThen(Values values, BiConsumer<T, U> first, BiConsumer<? super T, ? super U> after) {
        ScriptObjects.function(first);
        ScriptObjects.function(after);
        made(values);
        return (BiConsumer<T, U> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                first.accept(x, y);
                after.accept(x, y);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntConsumer andThen(Values values, IntConsumer first, IntConsumer after) {
        ScriptObjects.function(first);
        ScriptObjects.function(after);
        made(values);
        return (IntConsumer & ScriptMade) x -> {
            begin(values);
            try {
                first.accept(x);
                after.accept(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongConsumer andThen(Values values, LongConsumer first, LongConsumer after) {
        ScriptObjects.function(first);
        ScriptObjects.function(after);
        made(values);
        return (LongConsumer & ScriptMade) x -> {
            begin(values);
            try {
                first.accept(x);
                after.accept(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoubleConsumer andThen(Values values, DoubleConsumer first, DoubleConsumer after) {
        ScriptObjects.function(first);
        ScriptObjects.function(after);
        made(values);
        return (DoubleConsumer & ScriptMade) x -> {
            begin(values);
            try {
                first.accept(x);
                after.accept(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Predicate<T> and(Values values, Predicate<T> first, Predicate<? super T> other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (Predicate<T> & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) && other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Predicate<T> or(Values values, Predicate<T> first, Predicate<? super T> other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (Predicate<T> & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) || other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Predicate<T> negate(Values values, Predicate<T> predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (Predicate<T> & ScriptMade) x -> {
            begin(values);
            try {
                return !predicate.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T, U> BiPredicate<T, U> and(Values values, BiPredicate<T, U> first, BiPredicate<? super T, ? super U> other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (BiPredicate<T, U> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return first.test(x, y) && other.test(x, y);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T, U> BiPredicate<T, U> or(Values values, BiPredicate<T, U> first, BiPredicate<? super T, ? super U> other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (BiPredicate<T, U> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return first.test(x, y) || other.test(x, y);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T, U> BiPredicate<T, U> negate(Values values, BiPredicate<T, U> predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (BiPredicate<T, U> & ScriptMade) (x, y) -> {
            begin(values);
            try {
                return !predicate.test(x, y);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntPredicate and(Values values, IntPredicate first, IntPredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (IntPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) && other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntPredicate or(Values values, IntPredicate first, IntPredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (IntPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) || other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntPredicate negate(Values values, IntPredicate predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (IntPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return !predicate.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongPredicate and(Values values, LongPredicate first, LongPredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (LongPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) && other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongPredicate or(Values values, LongPredicate first, LongPredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (LongPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) || other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongPredicate negate(Values values, LongPredicate predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (LongPredicate & ScriptMade) x -> {
            begin(values);
            try {
                return !predicate.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoublePredicate and(Values values, DoublePredicate first, DoublePredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (DoublePredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) && other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoublePredicate or(Values values, DoublePredicate first, DoublePredicate other) {
        ScriptObjects.function(first);
        ScriptObjects.function(other);
        made(values);
        return (DoublePredicate & ScriptMade) x -> {
            begin(values);
            try {
                return first.test(x) || other.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoublePredicate negate(Values values, DoublePredicate predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (DoublePredicate & ScriptMade) x -> {
            begin(values);
            try {
                return !predicate.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    public static <T> Predicate<T> predicateNot(Values values, Predicate<? super T> predicate) {
        ScriptObjects.function(predicate);
        made(values);
        return (Predicate<T> & ScriptMade) x -> {
            begin(values);
            try {
                return !predicate.test(x);
            } finally {
                values.meter.exit();
            }
        };
    }

    /** Compares like {@code ==} of MVEL. */
    public static <T> Predicate<T> predicateIsEqual(Values values, Object target) {
        made(values);
        return (Predicate<T> & ScriptMade) x -> values.equal(target, x);
    }

    public static IntUnaryOperator compose(Values values, IntUnaryOperator operator, IntUnaryOperator before) {
        ScriptObjects.function(operator);
        ScriptObjects.function(before);
        made(values);
        return (IntUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return operator.applyAsInt(before.applyAsInt(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntUnaryOperator andThen(Values values, IntUnaryOperator operator, IntUnaryOperator after) {
        ScriptObjects.function(operator);
        ScriptObjects.function(after);
        made(values);
        return (IntUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return after.applyAsInt(operator.applyAsInt(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static IntUnaryOperator intUnaryOperatorIdentity(Values values) {
        made(values);
        return (IntUnaryOperator & ScriptMade) x -> x;
    }

    public static LongUnaryOperator compose(Values values, LongUnaryOperator operator, LongUnaryOperator before) {
        ScriptObjects.function(operator);
        ScriptObjects.function(before);
        made(values);
        return (LongUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return operator.applyAsLong(before.applyAsLong(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongUnaryOperator andThen(Values values, LongUnaryOperator operator, LongUnaryOperator after) {
        ScriptObjects.function(operator);
        ScriptObjects.function(after);
        made(values);
        return (LongUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return after.applyAsLong(operator.applyAsLong(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static LongUnaryOperator longUnaryOperatorIdentity(Values values) {
        made(values);
        return (LongUnaryOperator & ScriptMade) x -> x;
    }

    public static DoubleUnaryOperator compose(Values values, DoubleUnaryOperator operator, DoubleUnaryOperator before) {
        ScriptObjects.function(operator);
        ScriptObjects.function(before);
        made(values);
        return (DoubleUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return operator.applyAsDouble(before.applyAsDouble(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoubleUnaryOperator andThen(Values values, DoubleUnaryOperator operator, DoubleUnaryOperator after) {
        ScriptObjects.function(operator);
        ScriptObjects.function(after);
        made(values);
        return (DoubleUnaryOperator & ScriptMade) x -> {
            begin(values);
            try {
                return after.applyAsDouble(operator.applyAsDouble(x));
            } finally {
                values.meter.exit();
            }
        };
    }

    public static DoubleUnaryOperator doubleUnaryOperatorIdentity(Values values) {
        made(values);
        return (DoubleUnaryOperator & ScriptMade) x -> x;
    }
}
