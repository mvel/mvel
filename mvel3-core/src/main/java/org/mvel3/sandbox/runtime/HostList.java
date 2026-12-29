package org.mvel3.sandbox.runtime;

import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.ListIterator;
import java.util.RandomAccess;

/** A list of the host, for reading. A change by the host is noticed in a loop if the size is another one. */
class HostList<E> extends ScriptList<E> implements HostView {

    final Boundary boundary;

    private final List<?>         host;
    private final boolean         isFast;
    private final boolean         hasIndex;
    /** Where the last element was read, if the host's list has no index: going through it would take the square of its size otherwise. */
    private       ListIterator<?> cursor;

    HostList(Boundary boundary, List<?> host) {
        super(boundary.values);
        meter.object(7);
        this.boundary = boundary;
        this.host     = host;
        this.isFast   = Boundary.isFast(host);
        this.hasIndex = host instanceof RandomAccess;
    }

    @Override
    public final List<?> host() {
        return host;
    }

    @Override
    final int count() {
        if (!isFast) {meter.checkTime();}
        return host.size();
    }

    @Override
    final int changes() {
        return count();
    }

    @Override
    final void lock() {}

    @Override
    final void unlock() {}

    @Override
    final Object at(int index) {
        if (!isFast) {meter.checkTime();}
        return boundary.enter(hasIndex ? host.get(index) : atCursor(index));
    }

    private Object atCursor(int index) {
        int fromEnd = Math.min(index, host.size() - index);
        try {
            if (cursor == null || Math.abs(cursor.nextIndex() - index) > fromEnd + 2) {
                cursor = null;
            } else {
                meter.steps(Math.abs(cursor.nextIndex() - index) >> 4);
                while (cursor.nextIndex() < index) {cursor.next();}
                while (cursor.nextIndex() > index) {cursor.previous();}
                return cursor.next();
            }
        } catch (ConcurrentModificationException e) {
            cursor = null; // the host has changed the list; whether that matters is for the caller to say
        }
        meter.steps(fromEnd >> 4);
        cursor = host.listIterator(index);
        return cursor.next();
    }

    @Override
    final void copyTo(int from, Object[] target) {
        meter.steps(target.length);
        for (int i = 0; i < target.length; i++) {target[i] = at(from + i);}
    }

    @Override
    final List<E> part(int from, int to) {
        return new PartOfList<>(this, null, from, to - from);
    }

    @Override
    final void checkPut() {
        throw HostView.readOnly();
    }

    @Override
    final void checkSplice() {
        throw HostView.readOnly();
    }

    @Override
    final void put(int index, Object element) {
        throw HostView.readOnly();
    }

    @Override
    final void store(int from, Object[] elements) {
        throw HostView.readOnly();
    }

    @Override
    final void splice(int from, int to, Object[] elements) {
        throw HostView.readOnly();
    }
}
