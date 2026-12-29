package org.mvel3.sandbox.runtime;

import java.util.List;

/** What {@code subList} gives. It keeps the whole list and a position in it, so a part of a part needs no more steps to read than the first one. */
final class PartOfList<E> extends ScriptList<E> {

    private final WholeList<E>  whole;
    /** The part that this one was taken from; null if that was the whole list. */
    private final PartOfList<E> parent;
    private final int           level;
    private final int           offset;
    private       int           size;
    private       int           expected;

    PartOfList(WholeList<E> whole, PartOfList<E> parent, int offset, int size) {
        super(whole.values);
        this.whole    = whole;
        this.parent   = parent;
        this.level    = parent == null ? 1 : parent.level + 1;
        this.offset   = offset;
        this.size     = size;
        this.expected = whole.changes();
    }

    @Override
    int count() {
        whole.checkChanges(expected);
        return size;
    }

    @Override
    int changes() {
        return whole.changes();
    }

    @Override
    void lock() {
        whole.lock();
    }

    @Override
    void unlock() {
        whole.unlock();
    }

    @Override
    boolean refusesNull() {
        return whole.refusesNull();
    }

    @Override
    Object at(int index) {
        return whole.at(offset + index);
    }

    @Override
    void put(int index, Object element) {
        whole.put(offset + index, element);
    }

    @Override
    void overwrite(Object[] elements) {
        System.arraycopy(elements, 0, whole.data, offset, elements.length);
    }

    @Override
    void copyTo(Object[] target) {
        System.arraycopy(whole.data, offset, target, 0, target.length);
    }

    @Override
    void checkPut() {
        whole.checkPut();
    }

    @Override
    void checkSplice() {
        whole.checkSplice();
    }

    @Override
    void splice(int from, int to, Object[] elements) {
        whole.checkChanges(expected);
        meter.steps(level);
        whole.splice(offset + from, offset + to, elements);
        for (PartOfList<E> part = this; part != null; part = part.parent) {
            part.size += elements.length - (to - from);
            part.expected = whole.changes();
        }
    }

    @Override
    List<E> part(int from, int to) {
        return new PartOfList<>(whole, this, offset + from, to - from);
    }
}
