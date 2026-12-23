package org.mvel3.collections;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public interface MvelIterable<T> extends Iterable<T> {

    @SafeVarargs
    static <T> MvelIterable<T> of(T... elements) {
        if (elements.length == 0) return empty();
        return new ArrayIterable<>(elements.clone());
    }

    @SuppressWarnings("unchecked")
    static <T> MvelIterable<T> empty() {
        return (MvelIterable<T>) ArrayIterable.EMPTY;
    }

    static <T> MvelIterable<T> from(Iterable<T> source) {
        if (source instanceof MvelIterable<T> mi) return mi;
        return source::iterator;
    }

    default MvelIterable<T> filter(Predicate<T> predicate) {
        return new FilteringIterable<>(this, predicate);
    }

    default <R> MvelIterable<R> map(Function<T, R> mapper) {
        return new MappingIterable<>(this, mapper);
    }

    default <R> MvelIterable<R> flatMap(Function<T, Iterable<R>> mapper) {
        return new FlatMappingIterable<>(this, mapper);
    }

    default MvelIterable<T> take(int n) {
        return new TakingIterable<>(this, n);
    }

    default MvelIterable<T> drop(int n) {
        return new DroppingIterable<>(this, n);
    }

    default MvelIterable<T> takeWhile(Predicate<T> predicate) {
        return new TakeWhileIterable<>(this, predicate);
    }

    default MvelIterable<T> dropWhile(Predicate<T> predicate) {
        return new DropWhileIterable<>(this, predicate);
    }

    default MvelIterable<T> distinct() {
        return new DistinctIterable<>(this);
    }

    default MvelIterable<T> peek(Consumer<T> action) {
        return new PeekingIterable<>(this, action);
    }

    default List<T> toList() {
        List<T> list = new ArrayList<>();
        forEach(list::add);
        return list;
    }

    default Set<T> toSet() {
        Set<T> set = new LinkedHashSet<>();
        forEach(set::add);
        return set;
    }

    default Optional<T> findFirst() {
        Iterator<T> it = iterator();
        return it.hasNext() ? Optional.ofNullable(it.next()) : Optional.empty();
    }

    default Optional<T> findLast() {
        T last = null;
        boolean found = false;
        for (T t : this) { last = t; found = true; }
        return found ? Optional.ofNullable(last) : Optional.empty();
    }

    default long count() {
        long c = 0;
        for (T ignored : this) c++;
        return c;
    }

    default boolean any(Predicate<T> predicate) {
        for (T t : this) if (predicate.test(t)) return true;
        return false;
    }

    default boolean all(Predicate<T> predicate) {
        for (T t : this) if (!predicate.test(t)) return false;
        return true;
    }

    default boolean none(Predicate<T> predicate) {
        return !any(predicate);
    }

    default Optional<T> reduce(BinaryOperator<T> accumulator) {
        Iterator<T> it = iterator();
        if (!it.hasNext()) return Optional.empty();
        T result = it.next();
        while (it.hasNext()) result = accumulator.apply(result, it.next());
        return Optional.of(result);
    }

    default T fold(T identity, BinaryOperator<T> accumulator) {
        T result = identity;
        for (T t : this) result = accumulator.apply(result, t);
        return result;
    }

    default boolean contains(T element) {
        for (T t : this) if (Objects.equals(t, element)) return true;
        return false;
    }

    default boolean isEmpty() {
        return !iterator().hasNext();
    }

    /** @experimental Caches evaluated elements for subsequent iterations. */
    default MvelIterable<T> memoize() {
        return new MemoizingIterable<>(this);
    }

    default Stream<T> stream() {
        return StreamSupport.stream(spliterator(), false);
    }
}
