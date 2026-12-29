package org.mvel3.sandbox.runtime;

import java.util.List;

/** A list that has its elements in an array of its own, not a part of another list. */
abstract class WholeList<E> extends ScriptList<E> {

    Object[] data;
    int      size;
    int      changes;
    int      locks;

    /** @param data is not copied */
    WholeList(Values values, Object[] data, int size) {
        super(values);
        this.data = data;
        this.size = size;
    }

    @Override
    final int count() {
        return size;
    }

    @Override
    final int changes() {
        return changes;
    }

    @Override
    final void lock() {
        locks++;
    }

    @Override
    final void unlock() {
        locks--;
    }

    @Override
    final Object at(int index) {
        return data[index];
    }

    @Override
    final void put(int index, Object element) {
        data[index] = element;
    }

    @Override
    void overwrite(Object[] elements) {
        System.arraycopy(elements, 0, data, 0, size);
    }

    @Override
    final void copyTo(Object[] target) {
        System.arraycopy(data, 0, target, 0, size);
    }

    @Override
    void checkPut() {
        if (locks > 0) {throw inUse();}
    }

    @Override
    void checkSplice() {
        if (locks > 0) {throw inUse();}
    }

    @Override
    final List<E> part(int from, int to) {
        return new PartOfList<>(this, null, from, to - from);
    }
}
