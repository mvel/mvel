package org.mvel3.sandbox.runtime;

import java.lang.reflect.Array;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** What is called for the members of {@code Object}, {@code Objects}, {@code Optional} and enums; and the questions who has made an object. */
public final class ScriptObjects {

    /** The only enums of which the JDK may call methods. One of the host can implement {@code TemporalUnit}, for instance. */
    private static final Set<Class<?>> ENUMS = Set.of(ChronoUnit.class, DayOfWeek.class, Month.class, RoundingMode.class);

    private ScriptObjects() {}

    // Who has made it?

    /** For a receiver, or an argument, on which the JDK is going to call something. Passes null, so that the exception of Java follows. */
    public static <T> T value(T object) {
        if (isValue(object)) {return object;}
        throw new SecurityException(object.getClass().getName() + " is not a value of Java that is allowed here");
    }

    static boolean isValue(Object object) {
        return object == null || object instanceof ScriptDates.Adjuster || ENUMS.contains(object.getClass()) || !(object instanceof Enum) && Values.isPlain(object);
    }

    /** For a function that is going to be called. Refuses null, as Java does. */
    public static <T> T function(T function) {
        if (Objects.requireNonNull(function) instanceof ScriptMade) {return function;}
        throw new SecurityException(function.getClass().getName() + " is not a function of this script");
    }

    /** For a receiver whose own class charges and checks: a collection, an iterator, a function. One of the host needs a grant. Passes null. */
    public static <T> T receiver(T object) {
        if (object instanceof ScriptMade || object instanceof ScriptValue || object instanceof ScriptIterator || object instanceof AnyStream || isValue(object)) {return object;}
        throw new SecurityException(object.getClass().getName() + " is not an object of this script");
    }

    private static void begin(Values values, Object function) {
        function(function);
        values.meter.step();
    }

    /** Java refuses null here only when it needs the function. */
    private static void beginIfAny(Values values, Object function) {
        if (function != null) {function(function);}
        values.meter.step();
    }

    // Object and Comparable

    public static boolean equals(Values values, Object left, Object right) {
        return values.equal(Objects.requireNonNull(left), right);
    }

    public static int hashCode(Values values, Object object) {
        return values.hash(Objects.requireNonNull(object));
    }

    public static String toString(Values values, Object object) {
        return values.text(Objects.requireNonNull(object));
    }

    public static int compareTo(Values values, Object left, Object right) {
        return values.compare(left, right);
    }

    // Objects

    public static boolean objectsEquals(Values values, Object left, Object right) {
        return values.equal(left, right);
    }

    /** Goes into arrays, unlike {@code equals}. */
    public static boolean objectsDeepEquals(Values values, Object left, Object right) {
        values.meter.step();
        if (left == right) {return true;}
        if (left == null || right == null) {return false;}
        if (left instanceof Object[] l && right instanceof Object[] r) {
            if (l.length != r.length) {return false;}
            values.meter.enter();
            try {
                for (int i = 0; i < l.length; i++) {
                    if (!objectsDeepEquals(values, l[i], r[i])) {return false;}
                }
                return true;
            } finally {
                values.meter.exit();
            }
        }
        if (!left.getClass().isArray() || left.getClass() != right.getClass()) {return values.equal(left, right);}
        int length = Array.getLength(left);
        if (length != Array.getLength(right)) {return false;}
        values.meter.bulk(length);
        return Objects.deepEquals(left, right); // both are arrays of the same primitive type
    }

    public static int objectsHashCode(Values values, Object object) {
        return values.hash(object);
    }

    public static int objectsHash(Values values, Object... objects) {
        values.meter.step();
        if (objects == null) {return 0;}
        int result = 1;
        for (Object object : objects) {result = 31 * result + values.hash(object);}
        return result;
    }

    public static String objectsToString(Values values, Object object) {
        return values.text(object);
    }

    public static String objectsToString(Values values, Object object, String otherwise) {
        if (object != null) {return values.text(object);}
        values.meter.step();
        return otherwise;
    }

    /** As in Java, does not ask if both are the same. */
    public static <T> int objectsCompare(Values values, T left, T right, Comparator<? super T> order) {
        values.meter.step();
        return left == right ? 0 : function(order).compare(left, right);
    }

    public static <T> T objectsRequireNonNull(Values values, T object, Supplier<String> message) {
        values.meter.step();
        if (object != null) {return object;}
        throw ScriptErrors.nullPointer(values, message == null ? null : function(message).get());
    }

    public static <T> T objectsRequireNonNull(Values values, T object, String message) {
        values.meter.step();
        if (object != null) {return object;}
        throw ScriptErrors.nullPointer(values, message);
    }

    public static <T> T objectsRequireNonNullElseGet(Values values, T object, Supplier<? extends T> other) {
        values.meter.step();
        return object != null ? object : Objects.requireNonNull(function(other).get());
    }

    // Optional

    public static <T> void ifPresent(Values values, Optional<T> optional, Consumer<? super T> action) {
        beginIfAny(values, action);
        optional.ifPresent(action);
    }

    public static <T> void ifPresentOrElse(Values values, Optional<T> optional, Consumer<? super T> action, Runnable otherwise) {
        beginIfAny(values, action);
        if (otherwise != null) {function(otherwise);}
        optional.ifPresentOrElse(action, otherwise);
    }

    public static <T> Optional<T> filter(Values values, Optional<T> optional, Predicate<? super T> filter) {
        begin(values, filter);
        return optional.filter(filter);
    }

    public static <T, U> Optional<U> map(Values values, Optional<T> optional, Function<? super T, ? extends U> function) {
        begin(values, function);
        values.meter.object(1);
        return optional.map(function);
    }

    public static <T, U> Optional<U> flatMap(Values values, Optional<T> optional, Function<? super T, ? extends Optional<? extends U>> function) {
        begin(values, function);
        return optional.flatMap(function);
    }

    public static <T> Optional<T> or(Values values, Optional<T> optional, Supplier<? extends Optional<? extends T>> other) {
        begin(values, other);
        return optional.or(other);
    }

    public static <T> T orElseGet(Values values, Optional<T> optional, Supplier<? extends T> other) {
        beginIfAny(values, other);
        return optional.orElseGet(other);
    }

    public static <T, X extends Throwable> T orElseThrow(Values values, Optional<T> optional, Supplier<? extends X> error) throws X {
        beginIfAny(values, error);
        return optional.orElseThrow(error);
    }

    public static void ifPresent(Values values, OptionalInt optional, IntConsumer action) {
        beginIfAny(values, action);
        optional.ifPresent(action);
    }

    public static void ifPresentOrElse(Values values, OptionalInt optional, IntConsumer action, Runnable otherwise) {
        beginIfAny(values, action);
        if (otherwise != null) {function(otherwise);}
        optional.ifPresentOrElse(action, otherwise);
    }

    public static int orElseGet(Values values, OptionalInt optional, IntSupplier other) {
        beginIfAny(values, other);
        return optional.orElseGet(other);
    }

    public static <X extends Throwable> int orElseThrow(Values values, OptionalInt optional, Supplier<? extends X> error) throws X {
        beginIfAny(values, error);
        return optional.orElseThrow(error);
    }

    public static void ifPresent(Values values, OptionalLong optional, LongConsumer action) {
        beginIfAny(values, action);
        optional.ifPresent(action);
    }

    public static void ifPresentOrElse(Values values, OptionalLong optional, LongConsumer action, Runnable otherwise) {
        beginIfAny(values, action);
        if (otherwise != null) {function(otherwise);}
        optional.ifPresentOrElse(action, otherwise);
    }

    public static long orElseGet(Values values, OptionalLong optional, LongSupplier other) {
        beginIfAny(values, other);
        return optional.orElseGet(other);
    }

    public static <X extends Throwable> long orElseThrow(Values values, OptionalLong optional, Supplier<? extends X> error) throws X {
        beginIfAny(values, error);
        return optional.orElseThrow(error);
    }

    public static void ifPresent(Values values, OptionalDouble optional, DoubleConsumer action) {
        beginIfAny(values, action);
        optional.ifPresent(action);
    }

    public static void ifPresentOrElse(Values values, OptionalDouble optional, DoubleConsumer action, Runnable otherwise) {
        beginIfAny(values, action);
        if (otherwise != null) {function(otherwise);}
        optional.ifPresentOrElse(action, otherwise);
    }

    public static double orElseGet(Values values, OptionalDouble optional, DoubleSupplier other) {
        beginIfAny(values, other);
        return optional.orElseGet(other);
    }

    public static <X extends Throwable> double orElseThrow(Values values, OptionalDouble optional, Supplier<? extends X> error) throws X {
        beginIfAny(values, error);
        return optional.orElseThrow(error);
    }

    // Constants by their name

    /** The name can be long, and is part of the message if there is no such constant. */
    private static void named(Values values, String name) {
        values.meter.step();
        if (name.length() > 100) {throw ScriptErrors.illegalArgument("There is no constant with this name");}
    }

    public static RoundingMode roundingModeValueOf(Values values, String name) {
        named(values, name);
        return RoundingMode.valueOf(name);
    }

    public static DayOfWeek dayOfWeekValueOf(Values values, String name) {
        named(values, name);
        return DayOfWeek.valueOf(name);
    }

    public static Month monthValueOf(Values values, String name) {
        named(values, name);
        return Month.valueOf(name);
    }

    public static ChronoUnit chronoUnitValueOf(Values values, String name) {
        named(values, name);
        return ChronoUnit.valueOf(name);
    }
}
