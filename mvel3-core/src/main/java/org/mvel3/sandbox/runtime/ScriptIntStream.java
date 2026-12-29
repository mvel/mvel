package org.mvel3.sandbox.runtime;

import java.util.IntSummaryStatistics;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.LongPredicate;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What a script gets for {@link IntStream}. The other two for numbers are the same but for the types. */
final class ScriptIntStream extends AnyStream<Integer, IntStream> implements IntStream {

    ScriptIntStream(Pipe pipe) {
        super(pipe);
    }

    private static LongPredicate test(IntPredicate filter) {
        function(filter);
        return element -> filter.test((int) element);
    }

    private OptionalInt optional(Pipe.Last last) {
        pipe.meter.object(2);
        return last.isFound ? OptionalInt.of((int) last.number) : OptionalInt.empty();
    }

    @Override
    public IntStream unordered() {
        return new ScriptIntStream(pipe.same());
    }

    @Override
    public IntStream filter(IntPredicate filter) {
        return new ScriptIntStream(pipe.filter(test(filter)));
    }

    @Override
    public IntStream map(IntUnaryOperator function) {
        function(function);
        return new ScriptIntStream(pipe.map((long element) -> function.applyAsInt((int) element)));
    }

    @Override
    public <U> Stream<U> mapToObj(IntFunction<? extends U> function) {
        function(function);
        return new ScriptStream<>(pipe.toObjects(element -> function.apply((int) element)));
    }

    @Override
    public LongStream mapToLong(IntToLongFunction function) {
        function(function);
        return new ScriptLongStream(pipe.map((long element) -> function.applyAsLong((int) element)));
    }

    @Override
    public DoubleStream mapToDouble(IntToDoubleFunction function) {
        function(function);
        return new ScriptDoubleStream(pipe.map((long element) -> Double.doubleToRawLongBits(function.applyAsDouble((int) element))));
    }

    @Override
    public LongStream asLongStream() {
        return new ScriptLongStream(pipe.same());
    }

    @Override
    public DoubleStream asDoubleStream() {
        return new ScriptDoubleStream(pipe.map((long element) -> Double.doubleToRawLongBits((double) element)));
    }

    @Override
    public Stream<Integer> boxed() {
        return new ScriptStream<>(pipe.boxed(element -> (int) element, Pipe.INTEGER));
    }

    @Override
    public IntStream flatMap(IntFunction<? extends IntStream> function) {
        function(function);
        return new ScriptIntStream(pipe.flatMap(null, element -> function.apply((int) element), IntStream.class));
    }

    @Override
    public IntStream mapMulti(IntMapMultiConsumer function) {
        function(function);
        return new ScriptIntStream(pipe.mapMulti(null, (results, element) -> function.accept((int) element, (IntConsumer & ScriptMade) result -> results.push((long) result))));
    }

    @Override
    public IntStream distinct() {
        return new ScriptIntStream(pipe.distinct(element -> (int) element));
    }

    @Override
    public IntStream sorted() {
        return new ScriptIntStream(pipe.sortedNumbers(false));
    }

    @Override
    public IntStream peek(IntConsumer action) {
        function(action);
        return new ScriptIntStream(pipe.peek((long element) -> action.accept((int) element)));
    }

    @Override
    public IntStream limit(long most) {
        return new ScriptIntStream(pipe.limit(most));
    }

    /** As in Java, 0 gives the same stream. */
    @Override
    public IntStream skip(long count) {
        return count == 0 ? this : new ScriptIntStream(pipe.skip(count));
    }

    @Override
    public IntStream takeWhile(IntPredicate filter) {
        return new ScriptIntStream(pipe.takeWhile(null, test(filter)));
    }

    @Override
    public IntStream dropWhile(IntPredicate filter) {
        return new ScriptIntStream(pipe.dropWhile(null, test(filter)));
    }

    // Last operations

    @Override
    public void forEach(IntConsumer action) {
        function(action);
        pipe.forEach((long element) -> action.accept((int) element));
    }

    @Override
    public void forEachOrdered(IntConsumer action) {
        forEach(action);
    }

    @Override
    public int[] toArray() {
        Numbers all = pipe.numbers();
        pipe.meter.memory(16 + 8L * all.size);
        pipe.meter.bulk(all.size);
        int[] result = new int[all.size];
        for (int i = 0; i < result.length; i++) {result[i] = (int) all.data[i];}
        return result;
    }

    @Override
    public int reduce(int first, IntBinaryOperator function) {
        function(function);
        return (int) pipe.reduce(true, first, (long l, long r) -> function.applyAsInt((int) l, (int) r)).number;
    }

    @Override
    public OptionalInt reduce(IntBinaryOperator function) {
        function(function);
        return optional(pipe.reduce(false, 0, (long l, long r) -> function.applyAsInt((int) l, (int) r)));
    }

    /** The last function is only for parallel work, so it is never called. */
    @Override
    public <R> R collect(Supplier<R> start, ObjIntConsumer<R> add, BiConsumer<R, R> combiner) {
        function(start);
        function(add);
        function(combiner);
        return cast(pipe.collect(start, null, (result, element) -> add.accept(cast(result), (int) element)));
    }

    @Override
    public int sum() {
        int[] sum = {0};
        pipe.forEach((long element) -> sum[0] += (int) element);
        return sum[0];
    }

    @Override
    public OptionalDouble average() {
        long[] sum = {0, 0};
        pipe.forEach((long element) -> {
            sum[0]++;
            sum[1] += element;
        });
        pipe.meter.object(2);
        return sum[0] == 0 ? OptionalDouble.empty() : OptionalDouble.of((double) sum[1] / sum[0]);
    }

    @Override
    public OptionalInt min() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Math.min((int) l, (int) r)));
    }

    @Override
    public OptionalInt max() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Math.max((int) l, (int) r)));
    }

    @Override
    public long count() {
        return pipe.count();
    }

    @Override
    public boolean anyMatch(IntPredicate filter) {
        return pipe.isAny(null, test(filter), true);
    }

    @Override
    public boolean allMatch(IntPredicate filter) {
        return !pipe.isAny(null, test(filter), false);
    }

    @Override
    public boolean noneMatch(IntPredicate filter) {
        return !pipe.isAny(null, test(filter), true);
    }

    @Override
    public OptionalInt findFirst() {
        return optional(pipe.first());
    }

    @Override
    public OptionalInt findAny() {
        return findFirst();
    }

    // What a script cannot call

    @Override
    public IntSummaryStatistics summaryStatistics() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public PrimitiveIterator.OfInt iterator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Spliterator.OfInt spliterator() {
        throw ScriptCollection.notAvailable();
    }
}
