package org.mvel3.sandbox.runtime;

/** What {@code Arrays.asList} gives: an array of the script as a list. A change of one is seen in the other; the length stays. */
final class ArrayView<E> extends WholeList<E> {

    ArrayView(Values values, Object[] array) {
        super(values, array, array.length);
        meter.object(4);
    }

    @Override
    void checkSplice() {
        throw new UnsupportedOperationException("The length of this list cannot be changed");
    }

    @Override
    void splice(int from, int to, Object[] elements) {
        if (elements.length != to - from) {checkSplice();}
        meter.bulk(elements.length);
        System.arraycopy(elements, 0, data, from, elements.length);
    }
}
