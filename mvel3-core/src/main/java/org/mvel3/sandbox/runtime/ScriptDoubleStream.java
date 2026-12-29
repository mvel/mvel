package org.mvel3.sandbox.runtime;

import java.util.DoubleSummaryStatistics;
import java.util.OptionalDouble;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.function.BiConsumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import java.util.function.DoubleToIntFunction;
import java.util.function.DoubleToLongFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongPredicate;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What a script gets for {@link DoubleStream}. The other two for numbers are the same but for the types. */
final class ScriptDoubleStream extends AnyStream<Double, DoubleStream> implements DoubleStream {

    ScriptDoubleStream(Pipe pipe) {
        super(pipe);
    }

    private static LongPredicate test(DoublePredicate filter) {
        function(filter);
        return element -> filter.test(Double.longBitsToDouble(element));
    }

    private OptionalDouble optional(Pipe.Last last) {
        pipe.meter.object(2);
        return last.isFound ? OptionalDouble.of(Double.longBitsToDouble(last.number)) : OptionalDouble.empty();
    }

    @Override
    public DoubleStream unordered() {
        return new ScriptDoubleStream(pipe.same());
    }

    @Override
    public DoubleStream filter(DoublePredicate filter) {
        return new ScriptDoubleStream(pipe.filter(test(filter)));
    }

    @Override
    public DoubleStream map(DoubleUnaryOperator function) {
        function(function);
        return new ScriptDoubleStream(pipe.map((long element) -> Double.doubleToRawLongBits(function.applyAsDouble(Double.longBitsToDouble(element)))));
    }

    @Override
    public <U> Stream<U> mapToObj(DoubleFunction<? extends U> function) {
        function(function);
        return new ScriptStream<>(pipe.toObjects(element -> function.apply(Double.longBitsToDouble(element))));
    }

    @Override
    public IntStream mapToInt(DoubleToIntFunction function) {
        function(function);
        return new ScriptIntStream(pipe.map((long element) -> function.applyAsInt(Double.longBitsToDouble(element))));
    }

    @Override
    public LongStream mapToLong(DoubleToLongFunction function) {
        function(function);
        return new ScriptLongStream(pipe.map((long element) -> function.applyAsLong(Double.longBitsToDouble(element))));
    }

    @Override
    public Stream<Double> boxed() {
        return new ScriptStream<>(pipe.boxed(element -> Double.longBitsToDouble(element), Pipe.BOX));
    }

    @Override
    public DoubleStream flatMap(DoubleFunction<? extends DoubleStream> function) {
        function(function);
        return new ScriptDoubleStream(pipe.flatMap(null, element -> function.apply(Double.longBitsToDouble(element)), DoubleStream.class));
    }

    @Override
    public DoubleStream mapMulti(DoubleMapMultiConsumer function) {
        function(function);
        return new ScriptDoubleStream(pipe.mapMulti(null, (results, element) -> function.accept(Double.longBitsToDouble(element), (DoubleConsumer & ScriptMade) result -> results.push(Double.doubleToRawLongBits(result)))));
    }

    @Override
    public DoubleStream distinct() {
        return new ScriptDoubleStream(pipe.distinct(element -> Double.longBitsToDouble(element)));
    }

    @Override
    public DoubleStream sorted() {
        return new ScriptDoubleStream(pipe.sortedNumbers(true));
    }

    @Override
    public DoubleStream peek(DoubleConsumer action) {
        function(action);
        return new ScriptDoubleStream(pipe.peek((long element) -> action.accept(Double.longBitsToDouble(element))));
    }

    @Override
    public DoubleStream limit(long most) {
        return new ScriptDoubleStream(pipe.limit(most));
    }

    /** As in Java, 0 gives the same stream. */
    @Override
    public DoubleStream skip(long count) {
        return count == 0 ? this : new ScriptDoubleStream(pipe.skip(count));
    }

    @Override
    public DoubleStream takeWhile(DoublePredicate filter) {
        return new ScriptDoubleStream(pipe.takeWhile(null, test(filter)));
    }

    @Override
    public DoubleStream dropWhile(DoublePredicate filter) {
        return new ScriptDoubleStream(pipe.dropWhile(null, test(filter)));
    }

    // Last operations

    @Override
    public void forEach(DoubleConsumer action) {
        function(action);
        pipe.forEach((long element) -> action.accept(Double.longBitsToDouble(element)));
    }

    @Override
    public void forEachOrdered(DoubleConsumer action) {
        forEach(action);
    }

    @Override
    public double[] toArray() {
        Numbers all = pipe.numbers();
        pipe.meter.memory(16 + 8L * all.size);
        pipe.meter.bulk(all.size);
        double[] result = new double[all.size];
        for (int i = 0; i < result.length; i++) {result[i] = Double.longBitsToDouble(all.data[i]);}
        return result;
    }

    @Override
    public double reduce(double first, DoubleBinaryOperator function) {
        function(function);
        return Double.longBitsToDouble(pipe.reduce(true, Double.doubleToRawLongBits(first), (long l, long r) -> Double.doubleToRawLongBits(function.applyAsDouble(Double.longBitsToDouble(l), Double.longBitsToDouble(r)))).number);
    }

    @Override
    public OptionalDouble reduce(DoubleBinaryOperator function) {
        function(function);
        return optional(pipe.reduce(false, 0, (long l, long r) -> Double.doubleToRawLongBits(function.applyAsDouble(Double.longBitsToDouble(l), Double.longBitsToDouble(r)))));
    }

    /** The last function is only for parallel work, so it is never called. */
    @Override
    public <R> R collect(Supplier<R> start, ObjDoubleConsumer<R> add, BiConsumer<R, R> combiner) {
        function(start);
        function(add);
        function(combiner);
        return cast(pipe.collect(start, null, (result, element) -> add.accept(cast(result), Double.longBitsToDouble(element))));
    }

    @Override
    public double sum() {
        return pipe.statistics().getSum();
    }

    @Override
    public OptionalDouble average() {
        DoubleSummaryStatistics all = pipe.statistics();
        pipe.meter.object(2);
        return all.getCount() == 0 ? OptionalDouble.empty() : OptionalDouble.of(all.getAverage());
    }

    @Override
    public OptionalDouble min() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Double.doubleToRawLongBits(Math.min(Double.longBitsToDouble(l), Double.longBitsToDouble(r)))));
    }

    @Override
    public OptionalDouble max() {
        return optional(pipe.reduce(false, 0, (long l, long r) -> Double.doubleToRawLongBits(Math.max(Double.longBitsToDouble(l), Double.longBitsToDouble(r)))));
    }

    @Override
    public long count() {
        return pipe.count();
    }

    @Override
    public boolean anyMatch(DoublePredicate filter) {
        return pipe.isAny(null, test(filter), true);
    }

    @Override
    public boolean allMatch(DoublePredicate filter) {
        return !pipe.isAny(null, test(filter), false);
    }

    @Override
    public boolean noneMatch(DoublePredicate filter) {
        return !pipe.isAny(null, test(filter), true);
    }

    @Override
    public OptionalDouble findFirst() {
        return optional(pipe.first());
    }

    @Override
    public OptionalDouble findAny() {
        return findFirst();
    }

    // What a script cannot call

    @Override
    public DoubleSummaryStatistics summaryStatistics() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public PrimitiveIterator.OfDouble iterator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Spliterator.OfDouble spliterator() {
        throw ScriptCollection.notAvailable();
    }
}
