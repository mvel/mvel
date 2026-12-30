package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.Charge;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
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
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Random chains of operations on a stream of ours and on one of the JDK: the same result, or the same exception, and the functions are called in the same order.
 *
 * <p>Wanted differences, which the chains avoid: {@code count()} calls all functions, where Java leaves some out if it knows the size; after {@code concat}, and in nested streams, Java can read ahead if not all elements are wanted;
 * and {@code sorted()} takes all elements, where Java does nothing if it knows that they are sorted. When
 * {@code mapMulti} goes on after the last element that is wanted, Java 25 still calls functions in a {@code flatMap} behind it, which Java 21 and ours do not.
 *
 * <p>Others, for which there are no chains: {@code sorted().distinct()} looks at all elements, where Java only compares neighbours, so it differs if the order does not agree with {@code equals}. A null function
 * or separator is refused when the collector is made, where Java often waits for the first element. A factory that gives null is refused also if there are no elements. A collection that is changed is noticed
 * after the element at which that happened, also if it was the last one and where Java does not look. {@code unordered()} always gives a new stream.
 */
class StreamsLikeJavaTest {

    private static final int SEEDS = 20 * LikeJava.SEEDS;

    /** One of the two that are compared. */
    private static final class Side {
        final boolean      isOurs;
        final Random       random;
        final Values       values = ValuesTest.values(LikeJava.MANY);
        final List<Object> log    = new ArrayList<>();
        final List<String> chain  = new ArrayList<>();
        /** Functions throw now and then, and streams are put inside each other freely. The calls are not compared, as Java can read ahead. */
        final boolean isFree;
        /** Not all elements may be read, so nothing that reads ahead can follow. */
        boolean hasConcat;
        boolean hasMulti;
        /** Java knows, or could know, that the elements are sorted. */
        boolean isSorted;
        int     nested;

        Side(boolean isOurs, int seed, boolean isFree) {
            this.isFree = isFree;
            this.isOurs = isOurs;
            this.random = new Random(seed);
        }

        int next(int bound) {
            return random.nextInt(bound);
        }

        void log(Object call) {
            log.add(call);
            if (log.size() > 20_000) {throw new IllegalStateException("endless");}
            if (isFree && call.hashCode() % 23 == 0) {throw new ArithmeticException();}
        }

        /** A static member of the JDK, or what stands for it. */
        @SuppressWarnings("unchecked")
        <T> T call(Class<?> type, String name, Class<?>[] types, Object... arguments) {
            try {
                Method method = type.getMethod(name, types);
                if (!isOurs) {return (T) method.invoke(null, arguments);}
                Object[] all = new Object[arguments.length + 1];
                all[0] = values;
                System.arraycopy(arguments, 0, all, 1, arguments.length);
                return (T) Guards.of(method, Charge.STREAM).replacement().invoke(null, all);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException cause) {throw cause;}
                throw new AssertionError(e);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        Stream<Object> of(Object... elements) {
            return isOurs ? ScriptStreams.streamOf(values, elements) : Stream.of(elements);
        }

        <T> Function<T, Object> function(String name, Function<T, Object> code) {
            return Made.function(e -> {
                log(name + " " + e);
                return code.apply(e);
            });
        }

        <T> Predicate<T> predicate(String name) {
            int salt = next(4);
            return Made.predicate(e -> {
                log(name + " " + e);
                return (number(e) + salt) % 3 != 0;
            });
        }

        IntPredicate intPredicate(String name) {
            Predicate<Object> test = predicate(name);
            return Made.intPredicate(test::test);
        }

        LongPredicate longPredicate(String name) {
            Predicate<Object> test = predicate(name);
            return Made.longPredicate(test::test);
        }

        DoublePredicate doublePredicate(String name) {
            Predicate<Object> test = predicate(name);
            return Made.doublePredicate(test::test);
        }

        <T> Comparator<T> comparator(String name) {
            boolean isBackwards = random.nextBoolean();
            return Made.comparator((l, r) -> {
                log(name + " " + l + " " + r);
                return isBackwards ? Integer.compare(number(r), number(l)) : Integer.compare(number(l), number(r));
            });
        }
    }

    private static int number(Object element) {
        return element == null ? 0 : element instanceof Number n ? Math.abs(n.intValue() % 1000) : element.toString().length();
    }

    private static final Class<?>[] NONE = {};

    private static Class<?>[] types(Class<?>... types) {
        return types;
    }

    // Sources

    private static BaseStream<?, ?> source(Side side) {
        Random   r        = side.random;
        int      size     = r.nextInt(8);
        Object[] elements = r.ints(size, 0, 30).mapToObj(i -> i == 0 && side.next(3) == 0 ? null : i < 5 ? "t" + i : (Object) (i % 12)).toArray();
        Object[] integers = r.ints(size, -5, 12).boxed().toArray();
        int      kind     = r.nextInt(27);
        side.chain.add("source " + kind + " " + Arrays.toString(elements) + Arrays.toString(integers));
        boolean ours = side.isOurs;
        side.isSorted |= kind >= 6 && kind <= 9;
        Values  v    = side.values;
        switch (kind) {
            case 0: return (ours ? ScriptCollections.newArrayList(v, ScriptCollections.listOf(v, integers)) : Arrays.asList(integers)).stream();
            case 1: return side.<Stream<?>>call(Arrays.class, "stream", types(Object[].class, int.class, int.class), elements, 0, size / 2);
            case 2: return side.of(elements);
            case 3: return side.<Stream<?>>call(Stream.class, "iterate", types(Object.class, UnaryOperator.class), 1, operator(side)).limit(size);
            case 4: return side.<Stream<?>>call(Stream.class, "iterate", types(Object.class, Predicate.class, UnaryOperator.class), 1, side.predicate("hasNext"), operator(side)).limit(20);
            case 5: {
                int[] n = {0};
                return side.<Stream<?>>call(Stream.class, "generate", types(Supplier.class), Made.supplier(() -> {
                    side.log("supply");
                    return n[0]++;
                })).limit(size);
            }
            case 6: return side.<IntStream>call(IntStream.class, "range", types(int.class, int.class), 5 - size, 5);
            case 7: return side.<IntStream>call(IntStream.class, "rangeClosed", types(int.class, int.class), Integer.MAX_VALUE - size, Integer.MAX_VALUE);
            case 8: return side.<LongStream>call(LongStream.class, "rangeClosed", types(long.class, long.class), Long.MAX_VALUE - size, Long.MAX_VALUE);
            case 9: return side.<LongStream>call(LongStream.class, "range", types(long.class, long.class), 3L, (long) size);
            case 10: return side.<IntStream>call(IntStream.class, "iterate", types(int.class, IntUnaryOperator.class), 1, Made.intUnaryOperator(i -> i * 3 + 1)).limit(size);
            case 11: return side.<LongStream>call(LongStream.class, "iterate", types(long.class, LongPredicate.class, LongUnaryOperator.class), 1L, side.longPredicate("hasNext"), Made.longUnaryOperator(i -> i * 3 + 1)).limit(20);
            case 12: return side.<DoubleStream>call(DoubleStream.class, "iterate", types(double.class, DoublePredicate.class, DoubleUnaryOperator.class), 1.5, side.doublePredicate("hasNext"), Made.doubleUnaryOperator(i -> i * 3 + 1)).limit(20);
            case 13: return side.<DoubleStream>call(DoubleStream.class, "of", types(double[].class), (Object) new double[] {0.1, 0.2, Double.NaN, -0.0, 0.0, 1e300, size});
            case 14: return ours ? ScriptStreams.chars(v, "a\ud83d\ude00b\ud83d") : "a\ud83d\ude00b\ud83d".chars();
            case 15: return ours ? ScriptStreams.codePoints(v, "a\ud83d\ude00b\ud83d") : "a\ud83d\ude00b\ud83d".codePoints();
            case 16: {
                String text = List.of("", "a", "a\n", "\n\nb", "a\r\nb\rc\n\r", "\r\n").get(r.nextInt(6));
                return ours ? ScriptStreams.lines(v, text) : text.lines();
            }
            case 17: return ours ? ScriptStreams.datesUntil(v, LocalDate.of(2024, 2, 27), LocalDate.of(2024, 2, 27).plusDays(size)) : LocalDate.of(2024, 2, 27).datesUntil(LocalDate.of(2024, 2, 27).plusDays(size));
            case 18: return ours ? ScriptStreams.datesUntil(v, LocalDate.of(2024, 1, 31), LocalDate.of(2024, 9, 1), Period.ofMonths(1 + size)) : LocalDate.of(2024, 1, 31).datesUntil(LocalDate.of(2024, 9, 1), Period.ofMonths(1 + size));
            case 19: return ours ? ScriptStreams.stream(v, Optional.of(size)) : Optional.of(size).stream();
            case 20: return ours ? ScriptStreams.stream(v, OptionalInt.empty()) : OptionalInt.empty().stream();
            case 21: return side.<Stream<?>>call(Stream.class, "ofNullable", types(Object.class), size == 0 ? null : (Object) size);
            case 22: return side.<LongStream>call(LongStream.class, "generate", types(LongSupplier.class), Made.longSupplier(() -> 7)).limit(size);
            case 23: return side.<IntStream>call(IntStream.class, "generate", types(IntSupplier.class), Made.intSupplier(() -> 7)).limit(size);
            case 24: return side.<DoubleStream>call(DoubleStream.class, "generate", types(DoubleSupplier.class), Made.doubleSupplier(() -> -0.0)).limit(size);
            case 25: {
                if (side.nested++ > 1) {return side.of(1, 2);}
                BaseStream<?, ?> left  = source(side);
                BaseStream<?, ?> right = source(side);
                side.hasConcat = true;
                if (left instanceof IntStream && right instanceof IntStream) {return side.<IntStream>call(IntStream.class, "concat", types(IntStream.class, IntStream.class), left, right);}
                if (left instanceof LongStream && right instanceof LongStream) {return side.<LongStream>call(LongStream.class, "concat", types(LongStream.class, LongStream.class), left, right);}
                return side.<Stream<?>>call(Stream.class, "concat", types(Stream.class, Stream.class), objects(left), objects(right));
            }
            default: return side.<IntStream>call(IntStream.class, "of", types(int[].class), (Object) new int[] {3, 1, 3, Integer.MIN_VALUE, size});
        }
    }

    private static UnaryOperator<Object> operator(Side side) {
        return Made.operator(e -> {
            side.log("next " + e);
            return (Integer) e + 2;
        });
    }

    private static Stream<?> objects(BaseStream<?, ?> stream) {
        return stream instanceof IntStream i ? i.boxed() : stream instanceof LongStream l ? l.boxed() : stream instanceof DoubleStream d ? d.boxed() : (Stream<?>) stream;
    }

    // Operations

    private static BaseStream<?, ?> operation(Side side, BaseStream<?, ?> stream) {
        int kind = side.next(18);
        int n    = side.next(6);
        if (!side.isFree && side.hasConcat && Set.of(0, 1, 2, 14).contains(kind)) {kind = 3;} // these can end it early
        if (kind == 11) {
            boolean isNatural = n == 0 || !(stream instanceof Stream);
            if (isNatural && side.isSorted) {kind = 3;}
            side.isSorted |= isNatural;
        }
        side.hasMulti |= kind == 14;
        side.hasConcat |= side.hasMulti && Set.of(8, 15, 16).contains(kind);
        side.chain.add(kind + " " + n);
        if (stream instanceof IntStream ints) {return ofInts(side, ints, kind, n);}
        if (stream instanceof LongStream longs) {return ofLongs(side, longs, kind, n);}
        if (stream instanceof DoubleStream doubles) {return ofDoubles(side, doubles, kind, n);}
        return ofObjects(side, ScriptMap.cast(stream), kind, n);
    }

    private static Stream<Object> inner(Side side, Object e, int n) {
        if (n == 0) {return null;}
        Stream<Object> endless = side.call(Stream.class, "iterate", types(Object.class, UnaryOperator.class), 1, operator(side));
        if (side.isFree && n > 3) {
            Stream<Object> multi = side.of(e, 1).mapMulti(Made.biConsumer((x, results) -> {
                for (int i = 0; i < 4; i++) {results.accept(number(x) + i);}
            }));
            return n == 4 ? multi : side.of(1, 2).flatMap(Made.function(x -> inner(side, x, number(x) % 2 == 0 ? 4 : 3))).sorted(Made.comparator((l, r) -> number(l) - number(r)));
        }
        return n == 1 ? endless.limit(number(e) % 4) : n == 2 ? side.of(e, e).peek(Made.consumer(x -> side.log("in " + x))) : side.of(e, 1, 2).filter(Made.predicate(x -> {
            side.log("inner " + x);
            return number(x) % 3 != 1;
        }));
    }

    private static BaseStream<?, ?> ofObjects(Side side, Stream<Object> s, int kind, int n) {
        switch (kind) {
            case 0: return s.limit(n - 1L);
            case 1: return s.takeWhile(side.predicate("takeWhile"));
            case 2: return s.limit(n + 3L);
            case 3: return s.filter(side.predicate("filter"));
            case 4: return s.map(side.function("map", e -> number(e) + 1));
            case 5: return s.mapToInt(Made.toInt(e -> number(side.function("toInt", x -> x).apply(e))));
            case 6: return s.mapToLong(Made.toLong(StreamsLikeJavaTest::number));
            case 7: return s.mapToDouble(Made.toDouble(e -> number(e) / 10.0));
            case 8: return s.flatMap(Made.function(e -> {
                side.log("flatMap " + e);
                return inner(side, e, n);
            }));
            case 9: return s.skip(n - 1L);
            case 10: return s.distinct();
            case 11: return n == 0 ? s.sorted() : s.sorted(side.comparator("sorted"));
            case 12: return s.peek(Made.consumer(e -> side.log("peek " + e)));
            case 13: return s.dropWhile(side.predicate("dropWhile"));
            case 14: return s.<Object>mapMulti(Made.biConsumer((e, results) -> {
                side.log("multi " + e);
                for (int i = 0; i < n; i++) {results.accept(number(e) + i);}
            }));
            case 15: return s.flatMapToInt(Made.function(e -> n == 0 ? null : side.<IntStream>call(IntStream.class, "range", types(int.class, int.class), 0, n)));
            case 16: return n < 2 ? s.flatMapToLong(Made.function(e -> side.<LongStream>call(LongStream.class, "of", types(long.class), (long) number(e))))
                          : n < 4 ? s.mapMultiToDouble(Made.biConsumer((e, results) -> results.accept(number(e) + 0.25)))
                          : s.flatMapToDouble(Made.function(e -> side.<DoubleStream>call(DoubleStream.class, "of", types(double.class), number(e) + 0.5)));
            default: return n < 2 ? s.mapMultiToInt(Made.biConsumer((e, results) -> results.accept(number(e)))) : n < 4 ? s.mapMultiToLong(Made.biConsumer((e, results) -> results.accept(number(e)))) : s.unordered();
        }
    }

    private static BaseStream<?, ?> ofInts(Side side, IntStream s, int kind, int n) {
        switch (kind) {
            case 0: return s.limit(n - 1L);
            case 1: return s.takeWhile(side.intPredicate("takeWhile"));
            case 2: return s.limit(n + 3L);
            case 3: return s.filter(side.intPredicate("filter"));
            case 4: return s.map(Made.intUnaryOperator(e -> {
                side.log("map " + e);
                return e * 3 + 1;
            }));
            case 5:
            case 6: return s.boxed();
            case 7: return n < 2 ? s.asLongStream() : n < 4 ? s.asDoubleStream() : s.mapToLong((java.util.function.IntToLongFunction & ScriptMade) e -> e * 4_000_000_000L);
            case 8: return s.flatMap((java.util.function.IntFunction<IntStream> & ScriptMade) e -> {
                side.log("flatMap " + e);
                return n == 0 ? null : side.<IntStream>call(IntStream.class, "iterate", types(int.class, IntUnaryOperator.class), e, Made.intUnaryOperator(x -> x + 1)).limit(n);
            });
            case 9: return s.skip(n - 1L);
            case 10: return s.distinct();
            case 11: return s.sorted();
            case 12: return s.peek(Made.intConsumer(e -> side.log("peek " + e)));
            case 13: return s.dropWhile(side.intPredicate("dropWhile"));
            case 14: return s.mapMulti((IntStream.IntMapMultiConsumer & ScriptMade) (e, results) -> {
                side.log("multi " + e);
                for (int i = 0; i < n; i++) {results.accept(e + i);}
            });
            case 15: return s.unordered();
            default: return s.mapToObj((java.util.function.IntFunction<Object> & ScriptMade) e -> "" + e);
        }
    }

    private static Object lastOfInts(Side side, IntStream s, int kind) {
        switch (kind) {
            case 0: return s.findFirst();
            case 1: return s.anyMatch(side.intPredicate("any"));
            case 2: return s.allMatch(side.intPredicate("all"));
            case 3: return s.noneMatch(side.intPredicate("none"));
            case 4:
            case 5: return s.toArray();
            case 6: s.forEach(Made.intConsumer(e -> side.log("each " + e))); return null;
            case 7: return s.reduce((java.util.function.IntBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 8:
            case 9: return s.reduce(1, (java.util.function.IntBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 10: return s.min();
            case 11: return s.max();
            case 12: return s.filter(side.intPredicate("before count")).count(); // so Java does not know the size
            case 13: return s.average();
            case 14: return s.collect(Made.supplier(() -> new Object[] {""}), (java.util.function.ObjIntConsumer<Object[]> & ScriptMade) (all, e) -> all[0] = all[0] + "," + e, Made.biConsumer((l, r) -> {}));
            default: return s.sum();
        }
    }

    private static BaseStream<?, ?> ofLongs(Side side, LongStream s, int kind, int n) {
        switch (kind) {
            case 0: return s.limit(n - 1L);
            case 1: return s.takeWhile(side.longPredicate("takeWhile"));
            case 2: return s.limit(n + 3L);
            case 3: return s.filter(side.longPredicate("filter"));
            case 4: return s.map(Made.longUnaryOperator(e -> {
                side.log("map " + e);
                return e * 3L + 1;
            }));
            case 5:
            case 6: return s.boxed();
            case 7: return n < 2 ? s.asDoubleStream() : n < 4 ? s.mapToInt((java.util.function.LongToIntFunction & ScriptMade) e -> (int) e) : s.mapToDouble((java.util.function.LongToDoubleFunction & ScriptMade) e -> e / 3.0);
            case 8: return s.flatMap((java.util.function.LongFunction<LongStream> & ScriptMade) e -> {
                side.log("flatMap " + e);
                return n == 0 ? null : side.<LongStream>call(LongStream.class, "iterate", types(long.class, LongUnaryOperator.class), e, Made.longUnaryOperator(x -> x + 1)).limit(n);
            });
            case 9: return s.skip(n - 1L);
            case 10: return s.distinct();
            case 11: return s.sorted();
            case 12: return s.peek(Made.longConsumer(e -> side.log("peek " + e)));
            case 13: return s.dropWhile(side.longPredicate("dropWhile"));
            case 14: return s.mapMulti((LongStream.LongMapMultiConsumer & ScriptMade) (e, results) -> {
                side.log("multi " + e);
                for (int i = 0; i < n; i++) {results.accept(e + i);}
            });
            case 15: return s.unordered();
            default: return s.mapToObj((java.util.function.LongFunction<Object> & ScriptMade) e -> "" + e);
        }
    }

    private static Object lastOfLongs(Side side, LongStream s, int kind) {
        switch (kind) {
            case 0: return s.findFirst();
            case 1: return s.anyMatch(side.longPredicate("any"));
            case 2: return s.allMatch(side.longPredicate("all"));
            case 3: return s.noneMatch(side.longPredicate("none"));
            case 4:
            case 5: return s.toArray();
            case 6: s.forEach(Made.longConsumer(e -> side.log("each " + e))); return null;
            case 7: return s.reduce((java.util.function.LongBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 8:
            case 9: return s.reduce(1, (java.util.function.LongBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 10: return s.min();
            case 11: return s.max();
            case 12: return s.filter(side.longPredicate("before count")).count(); // so Java does not know the size
            case 13: return s.average();
            case 14: return s.collect(Made.supplier(() -> new Object[] {""}), (java.util.function.ObjLongConsumer<Object[]> & ScriptMade) (all, e) -> all[0] = all[0] + "," + e, Made.biConsumer((l, r) -> {}));
            default: return s.sum();
        }
    }

    private static BaseStream<?, ?> ofDoubles(Side side, DoubleStream s, int kind, int n) {
        switch (kind) {
            case 0: return s.limit(n - 1L);
            case 1: return s.takeWhile(side.doublePredicate("takeWhile"));
            case 2: return s.limit(n + 3L);
            case 3: return s.filter(side.doublePredicate("filter"));
            case 4: return s.map(Made.doubleUnaryOperator(e -> {
                side.log("map " + e);
                return e * 1.5 + 1;
            }));
            case 5:
            case 6: return s.boxed();
            case 7: return n < 3 ? s.mapToInt((java.util.function.DoubleToIntFunction & ScriptMade) e -> (int) e) : s.mapToLong((java.util.function.DoubleToLongFunction & ScriptMade) e -> (long) e);
            case 8: return s.flatMap((java.util.function.DoubleFunction<DoubleStream> & ScriptMade) e -> {
                side.log("flatMap " + e);
                return n == 0 ? null : side.<DoubleStream>call(DoubleStream.class, "iterate", types(double.class, DoubleUnaryOperator.class), e, Made.doubleUnaryOperator(x -> x + 1)).limit(n);
            });
            case 9: return s.skip(n - 1L);
            case 10: return s.distinct();
            case 11: return s.sorted();
            case 12: return s.peek(Made.doubleConsumer(e -> side.log("peek " + e)));
            case 13: return s.dropWhile(side.doublePredicate("dropWhile"));
            case 14: return s.mapMulti((DoubleStream.DoubleMapMultiConsumer & ScriptMade) (e, results) -> {
                side.log("multi " + e);
                for (int i = 0; i < n; i++) {results.accept(e + i);}
            });
            case 15: return s.unordered();
            default: return s.mapToObj((java.util.function.DoubleFunction<Object> & ScriptMade) e -> "" + e);
        }
    }

    private static Object lastOfDoubles(Side side, DoubleStream s, int kind) {
        switch (kind) {
            case 0: return s.findFirst();
            case 1: return s.anyMatch(side.doublePredicate("any"));
            case 2: return s.allMatch(side.doublePredicate("all"));
            case 3: return s.noneMatch(side.doublePredicate("none"));
            case 4:
            case 5: return s.toArray();
            case 6: s.forEach(Made.doubleConsumer(e -> side.log("each " + e))); return null;
            case 7: return s.reduce((java.util.function.DoubleBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 8:
            case 9: return s.reduce(1, (java.util.function.DoubleBinaryOperator & ScriptMade) (l, r) -> l * 31 + r);
            case 10: return s.min();
            case 11: return s.max();
            case 12: return s.filter(side.doublePredicate("before count")).count(); // so Java does not know the size
            case 13: return s.average();
            case 14: return s.collect(Made.supplier(() -> new Object[] {""}), (java.util.function.ObjDoubleConsumer<Object[]> & ScriptMade) (all, e) -> all[0] = all[0] + "," + e, Made.biConsumer((l, r) -> {}));
            default: return s.sum();
        }
    }

    // Last operations

    private static Object last(Side side, BaseStream<?, ?> stream) {
        int kind = side.next(19);
        int n    = side.next(6);
        if (!side.isFree && side.hasConcat && Set.of(0, 1, 2, 3).contains(kind)) {kind = 4;}
        side.chain.add("last " + kind + " " + n);
        if (stream instanceof IntStream ints) {return lastOfInts(side, ints, kind);}
        if (stream instanceof LongStream longs) {return lastOfLongs(side, longs, kind);}
        if (stream instanceof DoubleStream doubles) {return lastOfDoubles(side, doubles, kind);}
        Stream<Object> s = ScriptMap.cast(stream);
        BinaryOperator<Object> join = Made.binaryOperator((l, r) -> {
            side.log("reduce " + l + " " + r);
            return l + "," + r;
        });
        switch (kind) {
            case 0: return s.findFirst();
            case 1: return s.anyMatch(side.predicate("any"));
            case 2: return s.allMatch(side.predicate("all"));
            case 3: return s.noneMatch(side.predicate("none"));
            case 4: return s.toArray();
            case 5: return s.toList();
            case 6: s.forEach(Made.consumer(e -> side.log("each " + e))); return null;
            case 7: return s.reduce(join);
            case 8: return s.reduce("first", join);
            case 9: return s.reduce(1, Made.biFunction((l, e) -> l * 31 + number(e)), Made.binaryOperator((l, r) -> l));
            case 10: return s.min(side.comparator("min"));
            case 11: return s.max(side.comparator("max"));
            case 12: return s.filter(side.predicate("before count")).count(); // so Java does not know the size
            case 13: return s.collect(Made.supplier(() -> {
                side.log("start");
                return new Object[] {""};
            }), Made.biConsumer((all, e) -> all[0] = all[0] + "," + e), Made.biConsumer((l, r) -> {}));
            default: return s.collect(collector(side, 0));
        }
    }

    // Collectors

    private static Collector<Object, ?, Object> collector(Side side, int depth) {
        int kind = side.next(depth > 2 ? 20 : 33);
        int n    = side.next(6);
        side.chain.add("collector " + kind + " " + n);
        Function<Object, Object> key   = side.function("key", e -> n == 0 && e == null ? null : number(e) % (n + 2));
        Function<Object, Object> value = side.function("value", e -> n == 1 && number(e) == 3 ? null : "v" + e);
        BinaryOperator<Object>   join  = Made.binaryOperator((l, r) -> {
            side.log("join " + l + " " + r);
            return l + "," + r;
        });
        Class<Collectors> c = Collectors.class;
        Class<?> f = Function.class, p = Predicate.class, k = Collector.class, b = BinaryOperator.class, s = Supplier.class;
        Supplier<Object> treeMap = Made.supplier(() -> side.isOurs ? ScriptCollections.newTreeMap(side.values) : new java.util.TreeMap<>());
        switch (kind) {
            case 0: return side.call(c, "toList", NONE);
            case 1: return side.call(c, "toSet", NONE);
            case 2: return side.call(c, "toUnmodifiableList", NONE);
            case 3: return side.call(c, "toUnmodifiableSet", NONE);
            case 4: return side.call(c, "toCollection", types(s), Made.supplier(() -> side.isOurs ? ScriptCollections.newLinkedHashSet(side.values) : new java.util.LinkedHashSet<>()));
            case 5: return side.call(c, "mapping", types(f, k), side.function("text", String::valueOf), n < 2 ? side.call(c, "joining", NONE) : n < 4 ? side.call(c, "joining", types(CharSequence.class), "--")
                                                                                                         : side.call(c, "joining", types(CharSequence.class, CharSequence.class, CharSequence.class), ", ", "[", "]"));
            case 6: return side.call(c, "counting", NONE);
            case 7: return side.call(c, "summingInt", types(java.util.function.ToIntFunction.class), Made.toInt(e -> number(e) * 100_000_000));
            case 8: return side.call(c, "summingLong", types(java.util.function.ToLongFunction.class), Made.toLong(e -> number(e) * Long.MAX_VALUE));
            case 9: return side.call(c, "summingDouble", types(java.util.function.ToDoubleFunction.class), Made.toDouble(e -> number(e) == 5 ? 1e100 : number(e) / 10.0));
            case 10: return side.call(c, "averagingInt", types(java.util.function.ToIntFunction.class), Made.toInt(e -> number(e) * 100_000_000));
            case 11: return side.call(c, "averagingLong", types(java.util.function.ToLongFunction.class), Made.toLong(e -> number(e) * Long.MAX_VALUE));
            case 12: return side.call(c, "averagingDouble", types(java.util.function.ToDoubleFunction.class), Made.toDouble(e -> number(e) / 10.0));
            case 13: return side.call(c, "minBy", types(Comparator.class), side.comparator("minBy"));
            case 14: return side.call(c, "maxBy", types(Comparator.class), side.comparator("maxBy"));
            case 15: return side.call(c, "reducing", types(b), join);
            case 16: return side.call(c, "reducing", types(Object.class, b), "first", join);
            case 17: return side.call(c, "reducing", types(Object.class, f, b), "first", value, join);
            case 18: return side.call(c, "toMap", types(f, f), key, value);
            case 19: return side.call(c, "toMap", types(f, f, b), key, value, join);
            case 20: return side.call(c, "toMap", types(f, f, b, s), key, value, join, treeMap);
            case 21: return side.call(c, "toUnmodifiableMap", types(f, f), side.function("key", e -> e), value);
            case 22: return side.call(c, "toUnmodifiableMap", types(f, f, b), key, value, join);
            case 23: return side.call(c, "groupingBy", types(f), key);
            case 24: return side.call(c, "groupingBy", types(f, k), key, collector(side, depth + 1));
            case 25: return side.call(c, "groupingBy", types(f, s, k), key, treeMap, collector(side, depth + 1));
            case 26: return side.call(c, "partitioningBy", types(p), side.predicate("partition"));
            case 27: return side.call(c, "partitioningBy", types(p, k), side.predicate("partition"), collector(side, depth + 1));
            case 28: return side.call(c, "mapping", types(f, k), value, collector(side, depth + 1));
            case 29: return side.call(c, "filtering", types(p, k), side.predicate("filtering"), collector(side, depth + 1));
            case 30: return side.call(c, "flatMapping", types(f, k), Made.function(e -> inner(side, e, n)), collector(side, depth + 1));
            case 31: return side.call(c, "collectingAndThen", types(k, f), collector(side, depth + 1), Made.function(e -> side.isOurs ? side.values.text(e).length() : String.valueOf(e).length()));
            default: return side.call(c, "teeing", types(k, k, java.util.function.BiFunction.class), collector(side, depth + 1), collector(side, depth + 1), Made.biFunction((l, r) -> l == null || r == null));
        }
    }

    // Comparing

    /** With collections of the JDK. */
    private static Object plain(Object result) {
        if (result instanceof Optional<?> optional) {return List.of("optional", optional.map(StreamsLikeJavaTest::plain));}
        if (result instanceof int[] numbers) {return Arrays.stream(numbers).boxed().toList();}
        if (result instanceof long[] numbers) {return Arrays.stream(numbers).boxed().toList();}
        if (result instanceof double[] numbers) {return Arrays.stream(numbers).boxed().toList();}
        if (result instanceof Object[] objects) {return plain(Arrays.asList(objects));}
        if (result instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new HashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {copy.put(plain(entry.getKey()), plain(entry.getValue()));}
            return copy;
        }
        if (result instanceof Collection<?> collection) {
            List<Object> copy = new ArrayList<>();
            for (Object element : collection) {copy.add(plain(element));}
            return collection instanceof Set ? new HashSet<>(copy) : copy;
        }
        return result;
    }

    private static Object run(Side side) {
        try {
            BaseStream<?, ?> stream = source(side);
            for (int i = side.next(5); i > 0; i--) {stream = operation(side, stream);}
            return plain(last(side, stream));
        } catch (RuntimeException e) {
            return e.getClass().getSuperclass() == RuntimeException.class ? e.getClass() : e instanceof NullPointerException ? NullPointerException.class : e instanceof IllegalStateException ? IllegalStateException.class : e.getClass();
        }
    }

    /** Ours never calls a function that Java does not need for a value, so it does not throw where Java gives one. */
    @Test
    void whatGivesAValueInJavaGivesTheSameHere() {
        int found = 0;
        for (int seed = 0; seed < SEEDS; seed++) {
            Side   java     = new Side(false, seed, true);
            Object expected = run(java);
            if (expected instanceof Class) {continue;}
            assertThat(run(new Side(true, seed, true))).as("%s %s", seed, java.chain).isEqualTo(expected);
            found++;
        }
        assertThat(found).as("chains that give something").isGreaterThan(SEEDS / 3);
    }

    @Test
    void randomChainsBehaveAsInJava() {
        int found = 0;
        for (int seed = 0; seed < SEEDS; seed++) {
            Side   java     = new Side(false, seed, false);
            Side   ours     = new Side(true, seed, false);
            Object expected = run(java);
            Object result   = run(ours);
            assertThat(result).as("%s %s", seed, java.chain).isEqualTo(expected);
            assertThat(ours.log).as("calls %s %s", seed, java.chain).isEqualTo(java.log);
            if (!(expected instanceof Class)) {found++;}
        }
        assertThat(found).as("chains that give something").isGreaterThan(SEEDS * 2 / 3);
    }
}
