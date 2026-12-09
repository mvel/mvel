package org.mvel3.units;

public record HalfOpenRange<T extends Comparable<T>>(T begin, T end) implements Range<T> {

    @Override
    public boolean isInclusive() {
        return false;
    }

    @Override
    public boolean contains(T value) {
        return begin.compareTo(value) <= 0 && end.compareTo(value) > 0;
    }

    @Override
    public boolean isEmpty() {
        return begin.compareTo(end) >= 0;
    }

    @Override
    public boolean intersects(Range<T> other) {
        if (other.isInclusive()) {
            return begin.compareTo(other.end()) <= 0 && end.compareTo(other.begin()) > 0;
        }
        return begin.compareTo(other.end()) < 0 && end.compareTo(other.begin()) > 0;
    }

    @Override
    public Range<T> union(Range<T> other) {
        if (!intersects(other)) {
            throw new IllegalArgumentException("Cannot union disjoint ranges");
        }
        T minBegin = begin.compareTo(other.begin()) <= 0 ? begin : other.begin();
        T maxEnd = end.compareTo(other.end()) >= 0 ? end : other.end();
        return new HalfOpenRange<>(minBegin, maxEnd);
    }

    @Override
    public Range<T> intersection(Range<T> other) {
        T maxBegin = begin.compareTo(other.begin()) >= 0 ? begin : other.begin();
        T minEnd = end.compareTo(other.end()) <= 0 ? end : other.end();
        return new HalfOpenRange<>(maxBegin, minEnd);
    }
}
