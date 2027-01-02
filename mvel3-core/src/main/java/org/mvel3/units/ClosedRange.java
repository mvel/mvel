package org.mvel3.units;

public record ClosedRange<T extends Comparable<T>>(T begin, T end) implements Range<T> {

    @Override
    public boolean isInclusive() {
        return true;
    }

    @Override
    public boolean contains(T value) {
        return begin.compareTo(value) <= 0 && end.compareTo(value) >= 0;
    }

    @Override
    public boolean isEmpty() {
        return begin.compareTo(end) > 0;
    }

    @Override
    public boolean intersects(Range<T> other) {
        if (isEmpty() || other.isEmpty()) {
            return false;
        }
        if (other.isInclusive()) {
            return begin.compareTo(other.end()) <= 0 && end.compareTo(other.begin()) >= 0;
        }
        return begin.compareTo(other.end()) < 0 && end.compareTo(other.begin()) >= 0;
    }

    @Override
    public Range<T> union(Range<T> other) {
        if (!intersects(other)) {
            throw new IllegalArgumentException("Cannot union disjoint ranges");
        }
        T minBegin = begin.compareTo(other.begin()) <= 0 ? begin : other.begin();
        int endCmp = end.compareTo(other.end());
        T maxEnd = endCmp >= 0 ? end : other.end();
        // The result includes its end exactly when the range supplying the
        // larger end does; on a tie this (closed) range includes it.
        boolean inclusive = endCmp >= 0 || other.isInclusive();
        return inclusive ? new ClosedRange<>(minBegin, maxEnd)
                         : new HalfOpenRange<>(minBegin, maxEnd);
    }

    @Override
    public Range<T> intersection(Range<T> other) {
        T maxBegin = begin.compareTo(other.begin()) >= 0 ? begin : other.begin();
        int endCmp = end.compareTo(other.end());
        T minEnd = endCmp <= 0 ? end : other.end();
        // The result includes its end only when both ranges do at that
        // point; this range always does, so the other decides unless
        // this range's end is strictly smaller.
        boolean inclusive = endCmp < 0 || other.isInclusive();
        return inclusive ? new ClosedRange<>(maxBegin, minEnd)
                         : new HalfOpenRange<>(maxBegin, minEnd);
    }
}
