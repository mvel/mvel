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
    final void store(int from, Object[] elements) {
        System.arraycopy(elements, 0, data, from, elements.length);
    }

    @Override
    final void copyTo(int from, Object[] target) {
        System.arraycopy(data, from, target, 0, target.length);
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
