package org.mvel3.sandbox.runtime;

/** What a script gets for {@link java.util.ArrayList}. */
final class ScriptArrayList<E> extends WholeList<E> {

    /** A script can give any capacity. More than this is made only when it is needed. */
    static final int MAX_HINT = 1024;

    private static final int FIRST_CAPACITY = 10;

    ScriptArrayList(Values values) {
        this(values, NONE, 0);
    }

    ScriptArrayList(Values values, int capacity) {
        this(values);
        if (capacity < 0) {throw new IllegalArgumentException("Illegal Capacity: " + capacity);}
        ensureCapacity(capacity);
    }

    /** @param data belongs to the list from now on */
    ScriptArrayList(Values values, Object[] data, int size) {
        super(values, data, size);
        meter.object(4);
    }

    public void ensureCapacity(int capacity) {
        int hint = Math.min(capacity, MAX_HINT);
        meter.step();
        if (hint > data.length) {resize(hint);}
    }

    public void trimToSize() {
        meter.step();
        if (size < data.length) {resize(size);}
        changes++; // as in Java
    }

    private void resize(int capacity) {
        meter.object(capacity);
        meter.bulk(size);
        Object[] resized = new Object[capacity];
        System.arraycopy(data, 0, resized, 0, size);
        data = resized;
    }

    private void makeRoom(long needed) {
        if (needed <= data.length) {return;}
        long capacity = Math.max(needed, Math.max(FIRST_CAPACITY, data.length + (data.length >> 1)));
        if (capacity > Integer.MAX_VALUE - 8) {meter.memory(Long.MAX_VALUE);}
        resize((int) capacity);
    }

    /** By far the most frequent change, so it goes the short way. */
    @Override
    public boolean add(E element) {
        meter.step();
        checkSplice();
        if (size == data.length) {makeRoom(size + 1L);}
        data[size++] = element;
        changes++;
        return true;
    }

    /** As in Java, this ends a loop that is in use, though not if it is done through a part. */
    @Override
    void overwrite(Object[] elements) {
        super.overwrite(elements);
        changes++;
    }

    @Override
    void splice(int from, int to, Object[] elements) {
        int  tail    = size - to;
        long newSize = (long) from + elements.length + tail;
        meter.bulk((long) tail + elements.length + (to - from));
        makeRoom(newSize);
        System.arraycopy(data, to, data, from + elements.length, tail);
        System.arraycopy(elements, 0, data, from, elements.length);
        for (int i = (int) newSize; i < size; i++) {data[i] = null;}
        size = (int) newSize;
        changes++;
    }
}
