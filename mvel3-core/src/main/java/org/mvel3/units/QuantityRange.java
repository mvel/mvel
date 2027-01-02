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
        if (isEmpty() || other.isEmpty()) {
            return false;
        }
        // Begin points are always included; an end point is shared only
        // when the range ending there is inclusive.
        int beginVsOtherEnd = begin.siValue().compareTo(other.end().siValue());
        int otherBeginVsEnd = other.begin().siValue().compareTo(end.siValue());
        boolean startsBeforeOtherEnds = beginVsOtherEnd < 0
                || (beginVsOtherEnd == 0 && other.isInclusive());
        boolean otherStartsBeforeEnds = otherBeginVsEnd < 0
                || (otherBeginVsEnd == 0 && inclusive);
        return startsBeforeOtherEnds && otherStartsBeforeEnds;
    }

    @Override
    public Range<Quantity<D>> union(Range<Quantity<D>> other) {
        if (!intersects(other)) {
            throw new IllegalArgumentException("Cannot union disjoint ranges");
        }
        Quantity<D> minBegin = begin.siValue().compareTo(other.begin().siValue()) <= 0 ? begin : other.begin();
        int endCmp = end.siValue().compareTo(other.end().siValue());
        Quantity<D> maxEnd = endCmp >= 0 ? end : other.end();
        // The result includes its end exactly when the range supplying the
        // larger end does; on a tie, when either range does.
        boolean resultInclusive = endCmp > 0 ? inclusive
                : endCmp < 0 ? other.isInclusive()
                : inclusive || other.isInclusive();
        return new QuantityRange<>(minBegin, maxEnd, resultInclusive);
    }

    @Override
    public Range<Quantity<D>> intersection(Range<Quantity<D>> other) {
        Quantity<D> maxBegin = begin.siValue().compareTo(other.begin().siValue()) >= 0 ? begin : other.begin();
        int endCmp = end.siValue().compareTo(other.end().siValue());
        Quantity<D> minEnd = endCmp <= 0 ? end : other.end();
        // The result includes its end only when both ranges do at that
        // point: the range supplying the smaller end decides, and on a
        // tie both must be inclusive.
        boolean resultInclusive = endCmp < 0 ? inclusive
                : endCmp > 0 ? other.isInclusive()
                : inclusive && other.isInclusive();
        return new QuantityRange<>(maxBegin, minEnd, resultInclusive);
    }
}
