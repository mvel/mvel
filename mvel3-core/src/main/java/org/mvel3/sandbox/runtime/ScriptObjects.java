package org.mvel3.sandbox.runtime;

import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Set;

/** What is called for the members of {@code Object}, {@code Objects} and {@code Optional}; and the questions who has made an object. */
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
        return object == null || ENUMS.contains(object.getClass()) || !(object instanceof Enum) && Values.isPlain(object);
    }

    /** For a function that is going to be called. Refuses null, as Java does. */
    public static <T> T function(T function) {
        if (Objects.requireNonNull(function) instanceof ScriptMade) {return function;}
        throw new SecurityException(function.getClass().getName() + " is not a function of this script");
    }

    /** For a receiver whose own class charges and checks: a collection, an iterator, a function. One of the host needs a grant. Passes null. */
    public static <T> T receiver(T object) {
        if (object instanceof ScriptMade || object instanceof ScriptValue || object instanceof ScriptIterator || isValue(object)) {return object;}
        throw new SecurityException(object.getClass().getName() + " is not an object of this script");
    }
}
