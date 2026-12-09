package org.mvel3.units;

public sealed interface Range<T> permits ClosedRange, HalfOpenRange, QuantityRange {

    T begin();

    T end();

    boolean isInclusive();

    boolean contains(T value);

    boolean intersects(Range<T> other);

    Range<T> union(Range<T> other);

    Range<T> intersection(Range<T> other);

    boolean isEmpty();

    static <T extends Comparable<T>> Range<T> closed(T begin, T end) {
        return new ClosedRange<>(begin, end);
    }

    static <T extends Comparable<T>> Range<T> closedOpen(T begin, T end) {
        return new HalfOpenRange<>(begin, end);
    }

    static <D extends Dimension> Range<Quantity<D>> closedQuantity(Quantity<D> begin, Quantity<D> end) {
        return new QuantityRange<>(begin, end, true);
    }

    static <D extends Dimension> Range<Quantity<D>> closedOpenQuantity(Quantity<D> begin, Quantity<D> end) {
        return new QuantityRange<>(begin, end, false);
    }
}
