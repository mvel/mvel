package org.mvel3.sandbox.runtime;

import java.util.LongSummaryStatistics;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.function.BiConsumer;
import java.util.function.LongBinaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongToDoubleFunction;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.ObjLongConsumer;
import java.util.function.Supplier;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What a script gets for {@link LongStream}. The other two for numbers are the same but for the types. */
final class ScriptLongStream extends AnyStream<Long, LongStream> implements LongStream {

    ScriptLongStream(Pipe pipe) {
        super(pipe);
    }

    private static LongPredicate test(LongPredicate filter) {
        function(filter);
        return element -> filter.test(element);
    }

    private OptionalLong optional(Pipe.Last last) {
        pipe.meter.object(2);
        return last.isFound ? OptionalLong.of(last.number) : OptionalLong.empty();
    }

    @Override
    public LongStream unordered() {
        return new ScriptLongStream(pipe.same());
    }

    @Override
    public LongStream filter(LongPredicate filter) {
        return new ScriptLongStream(pipe.filter(test(filter)));
    }

    @Override
    public LongStream map(LongUnaryOperator function) {
        function(function);
        return new ScriptLongStream(pipe.map((long element) -> function.applyAsLong(element)));
    }

    @Override
    public <U> Stream<U> mapToObj(LongFunction<? extends U> function) {
        function(function);
        return new ScriptStream<>(pipe.toObjects(element -> function.apply(element)));
    }

    @Override
    public IntStream mapToInt(LongToIntFunction function) {
        function(function);
        return new ScriptIntStream(pipe.map((long element) -> function.applyAsInt(element)));
    }

    @Override
    public DoubleStream mapToDouble(LongToDoubleFunction function) {
        function(function);
        return new ScriptDoubleStream(pipe.map((long element) -> Double.doubleToRawLongBits(function.applyAsDouble(element))));
    }

    @Override
    public DoubleStream asDoubleStream() {
        return new ScriptDoubleStream(pipe.map((long element) -> Double.doubleToRawLongBits((double) element)));
    }

    @Override
    public Stream<Long> boxed() {
        return new ScriptStream<>(pipe.boxed(element -> element, Pipe.BOX));
    }

    @Override
    public LongStream flatMap(LongFunction<? extends LongStream> function) {
        function(function);
        return new ScriptLongStream(pipe.flatMap(null, element -> function.apply(element), LongStream.class));
    }

    @Override
    public LongStream mapMulti(LongMapMultiConsumer function) {
        function(function);
        return new ScriptLongStream(pipe.mapMulti(null, (results, element) -> function.accept(element, (LongConsumer & ScriptMade) result -> results.push(result))));
    }

    @Override
    public LongStream distinct() {
        return new ScriptLongStream(pipe.distinct(element -> element));
    }

    @Override
    public LongStream sorted() {
        return new ScriptLongStream(pipe.sortedNumbers(false));
    }

    @Override
    public LongStream peek(LongConsumer action) {
        function(action);
        return new ScriptLongStream(pipe.peek((long element) -> action.accept(element)));
    }

    @Override
    public LongStream limit(long most) {
        return new ScriptLongStream(pipe.limit(most));
    }

    /** As in Java, 0 gives the same stream. */
    @Override
    public LongStream skip(long count) {
        return count == 0 ? this : new ScriptLongStream(pipe.skip(count));
    }

    @Override
    public LongStream takeWhile(LongPredicate filter) {
        return new ScriptLongStream(pipe.takeWhile(null, test(filter)));
    }

    @Override
    public LongStream dropWhile(LongPredicate filter) {
        return new ScriptLongStream(pipe.dropWhile(null, test(filter)));
    }

    // Last operations

    @Override
    public void forEach(LongConsumer action) {
        function(action);
        pipe.forEach((long element) -> action.accept(element));
    }

    @Override
    public void forEachOrdered(LongConsumer action) {
        forEach(action);
    }

    @Override
    public long[] toArray() {
        Numbers all = pipe.numbers();
        pipe.meter.memory(16 + 8L * all.size);
        pipe.meter.bulk(all.size);
        long[] result = new long[all.size];
        for (int i = 0; i < result.length; i++) {result[i] = all.data[i];}
        return result;
    }

    @Override
    public long reduce(long first, LongBinaryOperator function) {
        function(function);
        return pipe.reduce(true, first, (long l, long r) -> function.applyAsLong(l, r)).number;
    }

    @Override
    public OptionalLong reduce(LongBinaryOperator function) {
        function(function);
        return optional(pipe.reduce(false, 0, (long l, long r) -> function.applyAsLong(l, r)));
    }

    /** The last function is only for parallel work, so it is never called. */
    @Override
    public <R> R collect(Supplier<R> start, ObjLongConsumer<R> add, BiConsumer<R, R> combiner) {
        function(start);
        function(add);
        function(combiner);
        return cast(pipe.collect(start, null, (result, element) -> add.accept(cast(result), element)));
    }

    @Override
    public long sum() {
        long[] sum = {0};
        pipe.forEach((long element) -> sum[0] += element);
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
    public OptionalLong min() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Math.min(l, r)));
    }

    @Override
    public OptionalLong max() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Math.max(l, r)));
    }

    @Override
    public long count() {
        return pipe.count();
    }

    @Override
    public boolean anyMatch(LongPredicate filter) {
        return pipe.isAny(null, test(filter), true);
    }

    @Override
    public boolean allMatch(LongPredicate filter) {
        return !pipe.isAny(null, test(filter), false);
    }

    @Override
    public boolean noneMatch(LongPredicate filter) {
        return !pipe.isAny(null, test(filter), true);
    }

    @Override
    public OptionalLong findFirst() {
        return optional(pipe.first());
    }

    @Override
    public OptionalLong findAny() {
        return findFirst();
    }

    // What a script cannot call

    @Override
    public LongSummaryStatistics summaryStatistics() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public PrimitiveIterator.OfLong iterator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Spliterator.OfLong spliterator() {
        throw ScriptCollection.notAvailable();
    }
}
