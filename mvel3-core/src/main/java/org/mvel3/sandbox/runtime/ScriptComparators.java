package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * What is called for the methods of {@link Comparator} except {@code compare}, for {@code Map.Entry.comparingBy..} and {@code Collections.reverseOrder}. What was called on a comparator has that as its second parameter.
 *
 * <p>The comparators of the JDK would call {@code compareTo} of a class of the host. And a script could put them inside each other so often that one call never ends. These charge a step and a level of depth each time.
 */
public final class ScriptComparators {

    private ScriptComparators() {}

    private abstract static class Order implements Comparator<Object>, ScriptMade {
        final Values values;

        Order(Values values) {
            this.values = values;
            values.meter.step();
            values.meter.object(4);
        }

        @Override
        public final int compare(Object left, Object right) {
            values.meter.enter();
            try {
                values.meter.step();
                return order(left, right);
            } finally {
                values.meter.exit();
            }
        }

        abstract int order(Object left, Object right);

        Order backwards() {
            return new Reversed(values, this);
        }

        Order then(Comparator<Object> next) {
            return new Then(values, this, next);
        }
    }

    private static final class Natural extends Order {
        Natural(Values values) {
            super(values);
        }

        @Override
        int order(Object left, Object right) {
            return values.compare(left, right);
        }
    }

    private static final class IgnoringCase extends Order {
        IgnoringCase(Values values) {
            super(values);
        }

        @Override
        int order(Object left, Object right) {
            return ScriptTexts.compareToIgnoreCase(values, (String) left, (String) right);
        }
    }

    private static final class Reversed extends Order {
        private final Comparator<Object> order;

        Reversed(Values values, Comparator<Object> order) {
            super(values);
            this.order = order;
        }

        @Override
        int order(Object left, Object right) {
            return order.compare(right, left);
        }

        @Override
        Order backwards() {
            return order instanceof Order known ? known : super.backwards();
        }
    }

    private static final class Then extends Order {
        private final Comparator<Object> first;
        private final Comparator<Object> next;

        Then(Values values, Comparator<Object> first, Comparator<Object> next) {
            super(values);
            this.first = first;
            this.next  = next;
        }

        @Override
        int order(Object left, Object right) {
            int result = first.compare(left, right);
            return result != 0 ? result : next.compare(left, right);
        }
    }

    /** As in Java, what follows is not asked about null. */
    private static final class Nulls extends Order {
        private final boolean            isFirst;
        /** Or null, if all others are equal. */
        private final Comparator<Object> others;

        Nulls(Values values, boolean isFirst, Comparator<Object> others) {
            super(values);
            this.isFirst = isFirst;
            this.others  = others;
        }

        @Override
        int order(Object left, Object right) {
            if (left == null) {return right == null ? 0 : isFirst ? -1 : 1;}
            if (right == null) {return isFirst ? 1 : -1;}
            return others == null ? 0 : others.compare(left, right);
        }

        @Override
        Order backwards() {
            return nested(() -> new Nulls(values, !isFirst, others == null ? null : ScriptComparators.reversed(values, others)));
        }

        @Override
        Order then(Comparator<Object> next) {
            return nested(() -> new Nulls(values, isFirst, others == null ? next : ScriptComparators.thenComparing(values, others, next)));
        }

        private Order nested(Supplier<Order> code) {
            values.meter.enter();
            try {
                return code.get();
            } finally {
                values.meter.exit();
            }
        }
    }

    private static final class By extends Order {
        private final Function<Object, Object> key;
        private final Comparator<Object>       order;

        By(Values values, Function<Object, Object> key, Comparator<Object> order) {
            super(values);
            this.key   = key;
            this.order = order;
        }

        @Override
        int order(Object left, Object right) {
            return order.compare(key.apply(left), key.apply(right));
        }
    }

    private static <T> T need(T object) {
        return Objects.requireNonNull(object);
    }

    private static <T> Comparator<T> by(Values values, Function<Object, Object> key, Comparator<?> order) {
        return ScriptMap.cast(new By(values, key, ScriptMap.cast(ScriptObjects.function(order))));
    }

    /** Whether it is what {@link #naturalOrder} gives. */
    static boolean isNatural(Comparator<?> order) {
        return order instanceof Natural;
    }

    static Comparator<String> ignoringCase(Values values) {
        return ScriptMap.cast(new IgnoringCase(values));
    }

    public static <T> Comparator<T> naturalOrder(Values values) {
        return ScriptMap.cast(new Natural(values));
    }

    public static <T> Comparator<T> reverseOrder(Values values) {
        return reversed(values, naturalOrder(values));
    }

    /** @param order can be null for the natural order */
    public static <T> Comparator<T> reverseOrder(Values values, Comparator<T> order) {
        return order == null ? reverseOrder(values) : reversed(values, order);
    }

    public static <T> Comparator<T> nullsFirst(Values values, Comparator<? super T> order) {
        return ScriptMap.cast(new Nulls(values, true, order == null ? null : ScriptMap.cast(ScriptObjects.function(order))));
    }

    public static <T> Comparator<T> nullsLast(Values values, Comparator<? super T> order) {
        return ScriptMap.cast(new Nulls(values, false, order == null ? null : ScriptMap.cast(ScriptObjects.function(order))));
    }

    public static <T, U> Comparator<T> comparing(Values values, Function<? super T, ? extends U> key) {
        return comparing(values, key, naturalOrder(values));
    }

    public static <T, U> Comparator<T> comparing(Values values, Function<? super T, ? extends U> key, Comparator<? super U> order) {
        return by(values, ScriptMap.cast(ScriptObjects.function(key)), order);
    }

    private static Object boxed(Values values, Object number) {
        values.meter.memory(24);
        return number;
    }

    public static <T> Comparator<T> comparingInt(Values values, ToIntFunction<? super T> key) {
        ToIntFunction<Object> known = ScriptMap.cast(ScriptObjects.function(key));
        return by(values, object -> boxed(values, known.applyAsInt(object)), naturalOrder(values));
    }

    public static <T> Comparator<T> comparingLong(Values values, ToLongFunction<? super T> key) {
        ToLongFunction<Object> known = ScriptMap.cast(ScriptObjects.function(key));
        return by(values, object -> boxed(values, known.applyAsLong(object)), naturalOrder(values));
    }

    public static <T> Comparator<T> comparingDouble(Values values, ToDoubleFunction<? super T> key) {
        ToDoubleFunction<Object> known = ScriptMap.cast(ScriptObjects.function(key));
        return by(values, object -> boxed(values, known.applyAsDouble(object)), naturalOrder(values));
    }

    public static <E> Comparator<E> comparingByKey(Values values) {
        return comparingByKey(values, naturalOrder(values));
    }

    public static <E> Comparator<E> comparingByKey(Values values, Comparator<?> order) {
        return by(values, entry -> ((ScriptEntry<?, ?>) need(entry)).key, order);
    }

    public static <E> Comparator<E> comparingByValue(Values values) {
        return comparingByValue(values, naturalOrder(values));
    }

    public static <E> Comparator<E> comparingByValue(Values values, Comparator<?> order) {
        return by(values, entry -> ((ScriptEntry<?, ?>) need(entry)).value(), order);
    }

    public static <T> Comparator<T> reversed(Values values, Comparator<T> order) {
        return ScriptMap.cast(ScriptObjects.function(order) instanceof Order known ? known.backwards() : new Reversed(values, ScriptMap.cast(order)));
    }

    public static <T> Comparator<T> thenComparing(Values values, Comparator<T> order, Comparator<? super T> next) {
        ScriptObjects.function(next);
        return ScriptMap.cast(ScriptObjects.function(order) instanceof Order known ? known.then(ScriptMap.cast(next)) : new Then(values, ScriptMap.cast(order), ScriptMap.cast(next)));
    }

    public static <T, U> Comparator<T> thenComparing(Values values, Comparator<T> order, Function<? super T, ? extends U> key, Comparator<? super U> next) {
        return thenComparing(values, order, comparing(values, key, next));
    }

    public static <T, U> Comparator<T> thenComparing(Values values, Comparator<T> order, Function<? super T, ? extends U> key) {
        return thenComparing(values, order, comparing(values, key));
    }

    public static <T> Comparator<T> thenComparingInt(Values values, Comparator<T> order, ToIntFunction<? super T> key) {
        return thenComparing(values, order, comparingInt(values, key));
    }

    public static <T> Comparator<T> thenComparingLong(Values values, Comparator<T> order, ToLongFunction<? super T> key) {
        return thenComparing(values, order, comparingLong(values, key));
    }

    public static <T> Comparator<T> thenComparingDouble(Values values, Comparator<T> order, ToDoubleFunction<? super T> key) {
        return thenComparing(values, order, comparingDouble(values, key));
    }
}
