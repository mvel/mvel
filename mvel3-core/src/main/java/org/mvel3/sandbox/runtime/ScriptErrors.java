package org.mvel3.sandbox.runtime;

import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;

/**
 * What is called for the exceptions that a script makes and catches.
 *
 * <p>They have no stack trace. To collect one takes 36 µs and 25 kB in a deep call, and a script could do that a million times.
 */
public final class ScriptErrors {

    /** What an exception with a stack trace costs. */
    private static final int STEPS           = 40;
    private static final int BYTES           = 1500;
    private static final int BYTES_OF_FRAME  = 25;
    private static final int FRAMES_OF_LEVEL = 10;
    /** The JVM keeps no more. */
    private static final int MOST_FRAMES     = 1024;
    private static final int MOST_TRACES     = 4;

    /** Made by a script or by one of our classes, with a message that contains nothing of the host. */
    private interface OfScript {}

    private ScriptErrors() {}

    private static void made(Values values) {
        values.meter.step();
        values.meter.object(5);
    }

    /** The class of the JDK, as the script and the host know no other. */
    private static String text(Throwable error) {
        String name = error.getClass().getSuperclass().getName();
        return error.getMessage() == null ? name : name + ": " + error.getMessage();
    }

    /** Of one that the script did not make, the message can contain anything. So it gets only the name of the class, and that only if the class is one of Java. */
    public static String getMessage(Values values, Throwable error) {
        values.meter.step();
        if (error instanceof OfScript) {return error.getMessage();}
        return isOfJava(error) ? error.getClass().getName() : "An error of the application";
    }

    private static boolean isOfJava(Throwable error) {
        ClassLoader loader = error.getClass().getClassLoader();
        return loader == null || loader == ClassLoader.getPlatformClassLoader();
    }

    /** For {@code "failed: " + e}: the class, and the message if the script or a class of ours made it. Null for one of the host, as only a grant allows to ask that. */
    static String print(Throwable error) {
        return error instanceof OfScript ? text(error) : isOfJava(error) ? error.getClass().getName() : null;
    }

    /** Called when a script catches an exception, and before each {@code finally} that one goes through, as nothing could charge for it when it was thrown. */
    public static void caught(Values values, Throwable error) {
        if (error instanceof LimitReached) {return;}
        values.meter.step();
        if (error instanceof OfScript) {return;}
        int       traces = 1;
        Throwable cause  = error;
        // the JDK often wraps one exception in another, and each has a trace. Those of the host are not asked
        while (traces < MOST_TRACES && isOfJava(cause) && (cause = cause.getCause()) != null) {traces++;}
        values.meter.steps(STEPS * traces);
        // it may have been thrown much deeper than here
        values.meter.memory(traces * (BYTES + BYTES_OF_FRAME * Math.min(MOST_FRAMES, FRAMES_OF_LEVEL * (long) values.meter.takeDeepest())));
    }

    static boolean isOfScript(Throwable error) {
        return error instanceof OfScript;
    }

    /** For exceptions that nobody has charged for, as Java or we throw and catch them inside. */
    static void hidden(Values values, int n) {
        values.meter.steps((long) STEPS * n);
        values.meter.memory(n * (BYTES + BYTES_OF_FRAME * Math.min(MOST_FRAMES, FRAMES_OF_LEVEL * (long) values.meter.depth())));
    }

    // For our own classes. The message says nothing about the values, and the script may read it.

    static ArithmeticException arithmetic(String message) {
        return new Arithmetic(message);
    }

    static IllegalArgumentException illegalArgument(String message) {
        return new IllegalArgument(message);
    }

    static NumberFormatException numberFormat(String message) {
        return new NumberFormat(message);
    }

    static NullPointerException nullPointer(Values values, String message) {
        made(values);
        return new NullPointer(message);
    }

    static DateTimeParseException dateTime(String message) {
        return new DateTime(message);
    }

    public static RuntimeException newRuntimeException(Values values) {
        return newRuntimeException(values, null);
    }

    public static RuntimeException newRuntimeException(Values values, String message) {
        made(values);
        return new Plain(message);
    }

    public static IllegalArgumentException newIllegalArgumentException(Values values) {
        return newIllegalArgumentException(values, null);
    }

    public static IllegalArgumentException newIllegalArgumentException(Values values, String message) {
        made(values);
        return new IllegalArgument(message);
    }

    public static IllegalStateException newIllegalStateException(Values values) {
        return newIllegalStateException(values, null);
    }

    public static IllegalStateException newIllegalStateException(Values values, String message) {
        made(values);
        return new IllegalState(message);
    }

    public static NoSuchElementException newNoSuchElementException(Values values) {
        return newNoSuchElementException(values, null);
    }

    public static NoSuchElementException newNoSuchElementException(Values values, String message) {
        made(values);
        return new NoSuchElement(message);
    }

    public static ArithmeticException newArithmeticException(Values values) {
        return newArithmeticException(values, null);
    }

    public static ArithmeticException newArithmeticException(Values values, String message) {
        made(values);
        return new Arithmetic(message);
    }

    private static final class Plain extends RuntimeException implements OfScript {
        private static final long serialVersionUID = 1L;

        Plain(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class IllegalArgument extends IllegalArgumentException implements OfScript {
        private static final long serialVersionUID = 1L;

        IllegalArgument(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class IllegalState extends IllegalStateException implements OfScript {
        private static final long serialVersionUID = 1L;

        IllegalState(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class NoSuchElement extends NoSuchElementException implements OfScript {
        private static final long serialVersionUID = 1L;

        NoSuchElement(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class Arithmetic extends ArithmeticException implements OfScript {
        private static final long serialVersionUID = 1L;

        Arithmetic(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class NumberFormat extends NumberFormatException implements OfScript {
        private static final long serialVersionUID = 1L;

        NumberFormat(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class NullPointer extends NullPointerException implements OfScript {
        private static final long serialVersionUID = 1L;

        NullPointer(String message) {
            super(message);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }

    private static final class DateTime extends DateTimeParseException implements OfScript {
        private static final long serialVersionUID = 1L;

        DateTime(String message) {
            super(message, "", 0);
        }

        @Override
        public Throwable fillInStackTrace() {
            return this;
        }

        @Override
        public String toString() {
            return text(this);
        }
    }
}
