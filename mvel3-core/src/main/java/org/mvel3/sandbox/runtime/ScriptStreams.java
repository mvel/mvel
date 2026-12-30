package org.mvel3.sandbox.runtime;

import java.time.LocalDate;
import java.time.Period;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.BaseStream;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What is called for all that makes a stream, except {@code stream()} of a collection: the static methods of the streams, and those of texts, arrays, dates and {@code Optional}. */
public final class ScriptStreams {

    private ScriptStreams() {}

    // Sources

    private static final Pipe.Source NOTHING = first -> {};

    private static Pipe.Source one(Object element) {
        return first -> first.push(element);
    }

    private static Pipe.Source one(long number) {
        return first -> first.push(number);
    }

    /** Is read when the stream runs. A change that adds or removes elements meanwhile ends it. */
    static <T> Stream<T> of(ScriptCollection<T> collection) {
        return new ScriptStream<>(new Pipe(collection.values, first -> {
            int expected = collection.changes();
            for (Iterator<T> all = collection.iterator(); all.hasNext(); ) {
                boolean isMoreWanted = first.push(all.next());
                collection.checkChanges(expected);
                if (!isMoreWanted) {return;}
            }
        }));
    }

    private interface NumberAt {
        long of(int index);
    }

    private static Pipe indexed(Values values, int from, int to, NumberAt numbers) {
        return new Pipe(values, first -> {
            for (int i = from; i < to; i++) {
                if (!first.push(numbers.of(i))) {return;}
            }
        });
    }

    /** As in Java. */
    private static void checkPart(int length, int from, int to) {
        if (from > to) {throw new ArrayIndexOutOfBoundsException("origin(" + from + ") > fence(" + to + ")");}
        if (from < 0) {throw new ArrayIndexOutOfBoundsException(from);}
        if (to > length) {throw new ArrayIndexOutOfBoundsException(to);}
    }

    /** @param hasNext null if there is no end */
    private static Pipe iterated(Values values, Object seed, Predicate<Object> hasNext, UnaryOperator<Object> next) {
        return new Pipe(values, first -> {
            Object element = seed;
            while ((hasNext == null || hasNext.test(element)) && first.push(element)) {element = next.apply(element);}
        });
    }

    private static Pipe iteratedNumbers(Values values, long seed, LongPredicate hasNext, LongUnaryOperator next) {
        return new Pipe(values, first -> {
            long number = seed;
            while ((hasNext == null || hasNext.test(number)) && first.push(number)) {number = next.applyAsLong(number);}
        });
    }

    private static Pipe generatedNumbers(Values values, LongSupplier supplier) {
        return new Pipe(values, first -> {
            boolean isMoreWanted;
            do {
                isMoreWanted = first.push(supplier.getAsLong());
            } while (isMoreWanted);
        });
    }

    /**
     * A stream of the host. It pushes until nothing more is wanted, as its {@code iterator()} can read ahead without end. If it never gives anything, nothing can stop it.
     * As in Java, it is only closed as an inner stream of {@code flatMap}. Otherwise that is up to the host.
     */
    static BaseStream<?, ?> of(Boundary boundary, BaseStream<?, ?> host) {
        Values values = boundary.values;
        if (host instanceof Stream<?> objects) {
            return new ScriptStream<>(new Pipe(values, host, first -> {
                OfHost to = new OfHost(first);
                to.run(() -> objects.sequential().anyMatch(element -> to.isOver() || to.isLast(first.push(boundary.enter(element)))));
            }));
        }
        if (host instanceof IntStream numbers) {
            return new ScriptIntStream(new Pipe(values, host, first -> {
                OfHost to = new OfHost(first);
                to.run(() -> numbers.sequential().anyMatch(number -> to.isOver() || to.isLast(first.push((long) number))));
            }));
        }
        if (host instanceof LongStream numbers) {
            return new ScriptLongStream(new Pipe(values, host, first -> {
                OfHost to = new OfHost(first);
                to.run(() -> numbers.sequential().anyMatch(number -> to.isOver() || to.isLast(first.push(number))));
            }));
        }
        if (host instanceof DoubleStream numbers) {
            return new ScriptDoubleStream(new Pipe(values, host, first -> {
                OfHost to = new OfHost(first);
                to.run(() -> numbers.sequential().anyMatch(number -> to.isOver() || to.isLast(first.push(Double.doubleToRawLongBits(number)))));
            }));
        }
        throw new SecurityException(host.getClass().getName() + " is not available in a sandboxed script");
    }

    /** The host could keep what we gave it, and call it later. */
    private static final class OfHost {
        private final Meter meter;
        private boolean     hasEnded;

        OfHost(Pipe.Stage first) {
            this.meter = first.meter;
        }

        boolean isOver() {
            if (!hasEnded) {meter.checkTime();}
            return hasEnded;
        }

        boolean isLast(boolean isMoreWanted) {
            hasEnded = hasEnded || !isMoreWanted;
            return hasEnded;
        }

        void run(Runnable stream) {
            try {
                stream.run();
            } finally {
                hasEnded = true;
            }
        }
    }

    // Texts

    private static String text(CharSequence text) {
        return (String) ScriptObjects.value(Objects.requireNonNull(text));
    }

    public static IntStream chars(Values values, CharSequence text) {
        String known = text(text);
        return new ScriptIntStream(indexed(values, 0, known.length(), known::charAt));
    }

    public static IntStream codePoints(Values values, CharSequence text) {
        String known = text(text);
        return new ScriptIntStream(new Pipe(values, first -> {
            for (int i = 0; i < known.length(); ) {
                int codePoint = known.codePointAt(i);
                i += Character.charCount(codePoint);
                if (!first.push((long) codePoint)) {return;}
            }
        }));
    }

    public static Stream<String> lines(Values values, String text) {
        int length = text.length();
        return new ScriptStream<>(new Pipe(values, first -> {
            for (int start = 0; start < length; ) {
                int end = start;
                while (end < length && text.charAt(end) != '\n' && text.charAt(end) != '\r') {
                    if ((++end & 63) == 0) {values.meter.step();}
                }
                values.meter.memory(48 + 3L * (end - start));
                if (!first.push(text.substring(start, end))) {return;}
                start = end + (end + 1 < length && text.charAt(end) == '\r' && text.charAt(end + 1) == '\n' ? 2 : 1);
            }
        }));
    }

    // Dates

    public static Stream<LocalDate> datesUntil(Values values, LocalDate from, LocalDate to) {
        return dates(values, from.datesUntil(to));
    }

    public static Stream<LocalDate> datesUntil(Values values, LocalDate from, LocalDate to, Period step) {
        return dates(values, from.datesUntil(to, step));
    }

    /** That of Java holds only a few numbers. */
    private static Stream<LocalDate> dates(Values values, Stream<LocalDate> java) {
        values.meter.memory(1_000);
        return new ScriptStream<>(new Pipe(values, first -> java.anyMatch(date -> {
            values.meter.object(12);
            return !first.push(date);
        })));
    }

    // Optional

    public static <T> Stream<T> stream(Values values, Optional<T> optional) {
        return new ScriptStream<>(new Pipe(values, optional.isEmpty() ? NOTHING : one(optional.get())));
    }

    public static IntStream stream(Values values, OptionalInt optional) {
        return new ScriptIntStream(new Pipe(values, optional.isEmpty() ? NOTHING : one((long) optional.getAsInt())));
    }

    public static LongStream stream(Values values, OptionalLong optional) {
        return new ScriptLongStream(new Pipe(values, optional.isEmpty() ? NOTHING : one(optional.getAsLong())));
    }

    public static DoubleStream stream(Values values, OptionalDouble optional) {
        return new ScriptDoubleStream(new Pipe(values, optional.isEmpty() ? NOTHING : one(Double.doubleToRawLongBits(optional.getAsDouble()))));
    }

    // Arrays. As in Java, an element is read when it is its turn.

    public static <T> Stream<T> arraysStream(Values values, T[] array) {
        return arraysStream(values, array, 0, array.length);
    }

    public static <T> Stream<T> arraysStream(Values values, T[] array, int from, int to) {
        checkPart(array.length, from, to);
        return new ScriptStream<>(new Pipe(values, first -> {
            for (int i = from; i < to; i++) {
                if (!first.push(array[i])) {return;}
            }
        }));
    }

    public static IntStream arraysStream(Values values, int[] array) {
        return arraysStream(values, array, 0, array.length);
    }

    public static IntStream arraysStream(Values values, int[] array, int from, int to) {
        checkPart(array.length, from, to);
        return new ScriptIntStream(indexed(values, from, to, i -> array[i]));
    }

    public static LongStream arraysStream(Values values, long[] array) {
        return arraysStream(values, array, 0, array.length);
    }

    public static LongStream arraysStream(Values values, long[] array, int from, int to) {
        checkPart(array.length, from, to);
        return new ScriptLongStream(indexed(values, from, to, i -> array[i]));
    }

    public static DoubleStream arraysStream(Values values, double[] array) {
        return arraysStream(values, array, 0, array.length);
    }

    public static DoubleStream arraysStream(Values values, double[] array, int from, int to) {
        checkPart(array.length, from, to);
        return new ScriptDoubleStream(indexed(values, from, to, i -> Double.doubleToRawLongBits(array[i])));
    }

    // Stream

    public static <T> Stream<T> streamEmpty(Values values) {
        return new ScriptStream<>(new Pipe(values, NOTHING));
    }

    public static <T> Stream<T> streamOf(Values values, T element) {
        return new ScriptStream<>(new Pipe(values, one(element)));
    }

    public static <T> Stream<T> streamOf(Values values, T[] elements) {
        return arraysStream(values, elements);
    }

    public static <T> Stream<T> streamOfNullable(Values values, T element) {
        return new ScriptStream<>(new Pipe(values, element == null ? NOTHING : one(element)));
    }

    public static <T> Stream<T> streamIterate(Values values, T seed, UnaryOperator<T> next) {
        return new ScriptStream<>(iterated(values, seed, null, cast(function(next))));
    }

    public static <T> Stream<T> streamIterate(Values values, T seed, Predicate<? super T> hasNext, UnaryOperator<T> next) {
        function(next);
        return new ScriptStream<>(iterated(values, seed, cast(function(hasNext)), cast(next)));
    }

    public static <T> Stream<T> streamGenerate(Values values, Supplier<? extends T> supplier) {
        function(supplier);
        return new ScriptStream<>(new Pipe(values, first -> {
            Object element;
            do {
                element = supplier.get();
            } while (first.push(element));
        }));
    }

    public static <T> Stream<T> streamConcat(Values values, Stream<? extends T> left, Stream<? extends T> right) {
        return new ScriptStream<>(Pipe.concat(values, left, right));
    }

    // IntStream

    public static IntStream intStreamEmpty(Values values) {
        return new ScriptIntStream(new Pipe(values, NOTHING));
    }

    public static IntStream intStreamOf(Values values, int element) {
        return new ScriptIntStream(new Pipe(values, one((long) element)));
    }

    public static IntStream intStreamOf(Values values, int[] elements) {
        return arraysStream(values, elements);
    }

    public static IntStream intStreamIterate(Values values, int seed, IntUnaryOperator next) {
        function(next);
        return new ScriptIntStream(iteratedNumbers(values, seed, null, element -> next.applyAsInt((int) element)));
    }

    public static IntStream intStreamIterate(Values values, int seed, IntPredicate hasNext, IntUnaryOperator next) {
        function(next);
        function(hasNext);
        return new ScriptIntStream(iteratedNumbers(values, seed, element -> hasNext.test((int) element), element -> next.applyAsInt((int) element)));
    }

    public static IntStream intStreamGenerate(Values values, IntSupplier supplier) {
        function(supplier);
        return new ScriptIntStream(generatedNumbers(values, supplier::getAsInt));
    }

    public static IntStream intStreamConcat(Values values, IntStream left, IntStream right) {
        return new ScriptIntStream(Pipe.concat(values, left, right));
    }

    public static IntStream intStreamRange(Values values, int from, int to) {
        return new ScriptIntStream(from < to ? range(values, from, to - 1) : new Pipe(values, NOTHING));
    }

    public static IntStream intStreamRangeClosed(Values values, int from, int to) {
        return new ScriptIntStream(range(values, from, to));
    }

    // LongStream

    public static LongStream longStreamEmpty(Values values) {
        return new ScriptLongStream(new Pipe(values, NOTHING));
    }

    public static LongStream longStreamOf(Values values, long element) {
        return new ScriptLongStream(new Pipe(values, one(element)));
    }

    public static LongStream longStreamOf(Values values, long[] elements) {
        return arraysStream(values, elements);
    }

    public static LongStream longStreamIterate(Values values, long seed, LongUnaryOperator next) {
        function(next);
        return new ScriptLongStream(iteratedNumbers(values, seed, null, element -> next.applyAsLong(element)));
    }

    public static LongStream longStreamIterate(Values values, long seed, LongPredicate hasNext, LongUnaryOperator next) {
        function(next);
        function(hasNext);
        return new ScriptLongStream(iteratedNumbers(values, seed, element -> hasNext.test(element), element -> next.applyAsLong(element)));
    }

    public static LongStream longStreamGenerate(Values values, LongSupplier supplier) {
        function(supplier);
        return new ScriptLongStream(generatedNumbers(values, supplier::getAsLong));
    }

    public static LongStream longStreamConcat(Values values, LongStream left, LongStream right) {
        return new ScriptLongStream(Pipe.concat(values, left, right));
    }

    public static LongStream longStreamRange(Values values, long from, long to) {
        return new ScriptLongStream(from < to ? range(values, from, to - 1) : new Pipe(values, NOTHING));
    }

    public static LongStream longStreamRangeClosed(Values values, long from, long to) {
        return new ScriptLongStream(range(values, from, to));
    }

    /** @param last is one of them */
    private static Pipe range(Values values, long from, long last) {
        return new Pipe(values, first -> {
            for (long i = from; i <= last; i++) {
                if (!first.push(i) || i == last) {return;}
            }
        });
    }

    // DoubleStream

    public static DoubleStream doubleStreamEmpty(Values values) {
        return new ScriptDoubleStream(new Pipe(values, NOTHING));
    }

    public static DoubleStream doubleStreamOf(Values values, double element) {
        return new ScriptDoubleStream(new Pipe(values, one(Double.doubleToRawLongBits(element))));
    }

    public static DoubleStream doubleStreamOf(Values values, double[] elements) {
        return arraysStream(values, elements);
    }

    public static DoubleStream doubleStreamIterate(Values values, double seed, DoubleUnaryOperator next) {
        function(next);
        return new ScriptDoubleStream(iteratedNumbers(values, Double.doubleToRawLongBits(seed), null, element -> Double.doubleToRawLongBits(next.applyAsDouble(Double.longBitsToDouble(element)))));
    }

    public static DoubleStream doubleStreamIterate(Values values, double seed, DoublePredicate hasNext, DoubleUnaryOperator next) {
        function(next);
        function(hasNext);
        return new ScriptDoubleStream(iteratedNumbers(values, Double.doubleToRawLongBits(seed), element -> hasNext.test(Double.longBitsToDouble(element)), element -> Double.doubleToRawLongBits(next.applyAsDouble(Double.longBitsToDouble(element)))));
    }

    public static DoubleStream doubleStreamGenerate(Values values, DoubleSupplier supplier) {
        function(supplier);
        return new ScriptDoubleStream(generatedNumbers(values, () -> Double.doubleToRawLongBits(supplier.getAsDouble())));
    }

    public static DoubleStream doubleStreamConcat(Values values, DoubleStream left, DoubleStream right) {
        return new ScriptDoubleStream(Pipe.concat(values, left, right));
    }
}
