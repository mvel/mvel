package org.mvel3.units;

public record QuantityRange<D extends Dimension>(Quantity<D> begin, Quantity<D> end,
                                                  boolean inclusive) implements Range<Quantity<D>> {

    @Override
    public Quantity<D> begin() {
        return begin;
    }

    @Override
    public Quantity<D> end() {
        return end;
    }

    @Override
    public boolean isInclusive() {
        return inclusive;
    }

    @Override
    public boolean contains(Quantity<D> value) {
        int cmpBegin = begin.siValue().compareTo(value.siValue());
        int cmpEnd = end.siValue().compareTo(value.siValue());
        if (inclusive) {
            return cmpBegin <= 0 && cmpEnd >= 0;
        }
        return cmpBegin <= 0 && cmpEnd > 0;
    }

    @Override
    public boolean isEmpty() {
        int cmp = begin.siValue().compareTo(end.siValue());
        return inclusive ? cmp > 0 : cmp >= 0;
    }

    @Override
    public boolean intersects(Range<Quantity<D>> other) {
        if (inclusive && other.isInclusive()) {
            return begin.siValue().compareTo(other.end().siValue()) <= 0
                    && end.siValue().compareTo(other.begin().siValue()) >= 0;
        }
        if (!inclusive && !other.isInclusive()) {
            return begin.siValue().compareTo(other.end().siValue()) < 0
                    && end.siValue().compareTo(other.begin().siValue()) < 0;
        }
        return begin.siValue().compareTo(other.end().siValue()) < 0
                && end.siValue().compareTo(other.begin().siValue()) >= 0;
    }

    @Override
    public Range<Quantity<D>> union(Range<Quantity<D>> other) {
        if (!intersects(other)) {
            throw new IllegalArgumentException("Cannot union disjoint ranges");
        }
        Quantity<D> minBegin = begin.siValue().compareTo(other.begin().siValue()) <= 0 ? begin : other.begin();
        Quantity<D> maxEnd = end.siValue().compareTo(other.end().siValue()) >= 0 ? end : other.end();
        return new QuantityRange<>(minBegin, maxEnd, inclusive);
    }

    @Override
    public Range<Quantity<D>> intersection(Range<Quantity<D>> other) {
        Quantity<D> maxBegin = begin.siValue().compareTo(other.begin().siValue()) >= 0 ? begin : other.begin();
        Quantity<D> minEnd = end.siValue().compareTo(other.end().siValue()) <= 0 ? end : other.end();
        return new QuantityRange<>(maxBegin, minEnd, inclusive);
    }
}
