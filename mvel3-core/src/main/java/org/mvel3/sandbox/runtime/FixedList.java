package org.mvel3.sandbox.runtime;

import java.util.Objects;

/** A list that cannot be changed: {@code List.of}, {@code nCopies}, {@code singletonList} and the like. Each attempt is refused, also one that would change nothing. */
final class FixedList<E> extends WholeList<E> {

    private final boolean refusesNull;

    /**
     * @param data        belongs to the list from now on
     * @param refusesNull as {@code List.of} does, also when it is asked for null
     */
    FixedList(Values values, Object[] data, boolean refusesNull) {
        super(values, data, data.length);
        meter.object(4);
        this.refusesNull = refusesNull;
        if (refusesNull) {
            for (Object element : data) {Objects.requireNonNull(element);}
        }
    }

    @Override
    boolean refusesNull() {
        return refusesNull;
    }

    @Override
    void checkPut() {
        throw new UnsupportedOperationException("This list cannot be changed");
    }

    @Override
    void checkSplice() {
        checkPut();
    }

    @Override
    void splice(int from, int to, Object[] elements) {
        checkPut();
    }
}
