package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.LongConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.stream.Collector;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What a script gets for {@link Stream}. */
final class ScriptStream<T> extends AnyStream<T, Stream<T>> implements Stream<T> {

    ScriptStream(Pipe pipe) {
        super(pipe);
    }

    private static <T> Predicate<Object> test(Predicate<? super T> filter) {
        return cast(function(filter));
    }

    private Optional<T> optional(Pipe.Last last) {
        pipe.meter.object(1);
        return cast(Optional.ofNullable(last.objectIfAny()));
    }

    @Override
    public Stream<T> unordered() {
        return new ScriptStream<>(pipe.same());
    }

    @Override
    public Stream<T> filter(Predicate<? super T> filter) {
        return new ScriptStream<>(pipe.filter(test(filter)));
    }

    @Override
    public <R> Stream<R> map(Function<? super T, ? extends R> function) {
        return new ScriptStream<>(pipe.map(ScriptMap.<Function<Object, Object>>cast(function(function))));
    }

    @Override
    public IntStream mapToInt(ToIntFunction<? super T> function) {
        function(function);
        return new ScriptIntStream(pipe.toNumbers(element -> function.applyAsInt(cast(element))));
    }

    @Override
    public LongStream mapToLong(ToLongFunction<? super T> function) {
        function(function);
        return new ScriptLongStream(pipe.toNumbers(cast(function)));
    }

    @Override
    public DoubleStream mapToDouble(ToDoubleFunction<? super T> function) {
        function(function);
        return new ScriptDoubleStream(pipe.toNumbers(element -> Double.doubleToRawLongBits(function.applyAsDouble(cast(element)))));
    }

    @Override
    public <R> Stream<R> flatMap(Function<? super T, ? extends Stream<? extends R>> function) {
        return new ScriptStream<>(pipe.flatMap(cast(function(function)), null, cast(Stream.class)));
    }

    @Override
    public IntStream flatMapToInt(Function<? super T, ? extends IntStream> function) {
        return new ScriptIntStream(pipe.flatMap(cast(function(function)), null, IntStream.class));
    }

    @Override
    public LongStream flatMapToLong(Function<? super T, ? extends LongStream> function) {
        return new ScriptLongStream(pipe.flatMap(cast(function(function)), null, LongStream.class));
    }

    @Override
    public DoubleStream flatMapToDouble(Function<? super T, ? extends DoubleStream> function) {
        return new ScriptDoubleStream(pipe.flatMap(cast(function(function)), null, DoubleStream.class));
    }

    @Override
    public <R> Stream<R> mapMulti(BiConsumer<? super T, ? super Consumer<R>> function) {
        function(function);
        return new ScriptStream<>(pipe.mapMulti((element, results) -> function.accept(cast(element), cast((Consumer<R> & ScriptMade) result -> results.push((Object) result))), null));
    }

    @Override
    public IntStream mapMultiToInt(BiConsumer<? super T, ? super IntConsumer> function) {
        function(function);
        return new ScriptIntStream(pipe.mapMulti((element, results) -> function.accept(cast(element), cast((IntConsumer & ScriptMade) result -> results.push((long) result))), null));
    }

    @Override
    public LongStream mapMultiToLong(BiConsumer<? super T, ? super LongConsumer> function) {
        function(function);
        return new ScriptLongStream(pipe.mapMulti((element, results) -> function.accept(cast(element), cast((LongConsumer & ScriptMade) results::push)), null));
    }

    @Override
    public DoubleStream mapMultiToDouble(BiConsumer<? super T, ? super DoubleConsumer> function) {
        function(function);
        return new ScriptDoubleStream(pipe.mapMulti((element, results) -> function.accept(cast(element), cast((DoubleConsumer & ScriptMade) result -> results.push(Double.doubleToRawLongBits(result)))), null));
    }

    @Override
    public Stream<T> distinct() {
        return new ScriptStream<>(pipe.distinct(null));
    }

    @Override
    public Stream<T> sorted() {
        return new ScriptStream<>(pipe.sorted(null));
    }

    @Override
    public Stream<T> sorted(Comparator<? super T> order) {
        return new ScriptStream<>(pipe.sorted(function(order)));
    }

    @Override
    public Stream<T> peek(Consumer<? super T> action) {
        return new ScriptStream<>(pipe.peek(ScriptMap.<Consumer<Object>>cast(function(action))));
    }

    @Override
    public Stream<T> limit(long most) {
        return new ScriptStream<>(pipe.limit(most));
    }

    /** As in Java, 0 gives the same stream. */
    @Override
    public Stream<T> skip(long count) {
        return count == 0 ? this : new ScriptStream<>(pipe.skip(count));
    }

    @Override
    public Stream<T> takeWhile(Predicate<? super T> filter) {
        return new ScriptStream<>(pipe.takeWhile(test(filter), null));
    }

    @Override
    public Stream<T> dropWhile(Predicate<? super T> filter) {
        return new ScriptStream<>(pipe.dropWhile(test(filter), null));
    }

    // Last operations

    @Override
    public void forEach(Consumer<? super T> action) {
        pipe.forEach(ScriptMap.<Consumer<Object>>cast(function(action)));
    }

    @Override
    public void forEachOrdered(Consumer<? super T> action) {
        forEach(action);
    }

    @Override
    public Object[] toArray() {
        return pipe.toArray();
    }

    @Override
    public <A> A[] toArray(IntFunction<A[]> generator) {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public List<T> toList() {
        return new FixedList<>(pipe.values, pipe.toArray(), false);
    }

    @Override
    public T reduce(T first, BinaryOperator<T> function) {
        return cast(pipe.reduce(true, first, ScriptMap.<BinaryOperator<Object>>cast(function(function))).object);
    }

    @Override
    public Optional<T> reduce(BinaryOperator<T> function) {
        return optional(pipe.reduce(false, null, ScriptMap.<BinaryOperator<Object>>cast(function(function))));
    }

    /** The last function is only for parallel work, so it is never called. */
    @Override
    public <U> U reduce(U first, BiFunction<U, ? super T, U> function, BinaryOperator<U> combiner) {
        function(function);
        function(combiner);
        return cast(pipe.reduce(true, first, (Object result, Object element) -> function.apply(cast(result), cast(element))).object);
    }

    @Override
    public <R> R collect(Supplier<R> start, BiConsumer<R, ? super T> add, BiConsumer<R, R> combiner) {
        function(start);
        function(add);
        function(combiner);
        return cast(pipe.collect(start, cast(add), null));
    }

    @Override
    public <R, A> R collect(Collector<? super T, A, R> collector) {
        ScriptCollector known = ScriptCollector.known(pipe.values, Objects.requireNonNull(collector));
        return cast(known.finish(pipe.collect(known::start, known::add, null)));
    }

    @Override
    public Optional<T> min(Comparator<? super T> order) {
        function(order);
        return optional(pipe.reduce(false, null, (Object l, Object r) -> order.compare(cast(l), cast(r)) <= 0 ? l : r));
    }

    @Override
    public Optional<T> max(Comparator<? super T> order) {
        function(order);
        return optional(pipe.reduce(false, null, (Object l, Object r) -> order.compare(cast(l), cast(r)) >= 0 ? l : r));
    }

    @Override
    public long count() {
        return pipe.count();
    }

    @Override
    public boolean anyMatch(Predicate<? super T> filter) {
        return pipe.isAny(test(filter), null, true);
    }

    @Override
    public boolean allMatch(Predicate<? super T> filter) {
        return !pipe.isAny(test(filter), null, false);
    }

    @Override
    public boolean noneMatch(Predicate<? super T> filter) {
        return !pipe.isAny(test(filter), null, true);
    }

    @Override
    public Optional<T> findFirst() {
        return optional(pipe.first());
    }

    @Override
    public Optional<T> findAny() {
        return findFirst();
    }
}
