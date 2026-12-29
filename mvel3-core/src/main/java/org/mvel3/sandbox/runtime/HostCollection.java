package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.Iterator;
import java.util.function.Predicate;

/** A collection of the host that is neither a list nor a set, for reading. */
class HostCollection<E> extends ScriptCollection<E> implements HostView {

    final Boundary boundary;

    private final Collection<?> host;

    HostCollection(Boundary boundary, Collection<?> host) {
        super(boundary.values);
        meter.object(4);
        this.boundary = boundary;
        this.host     = host;
    }

    @Override
    public final Collection<?> host() {
        return host;
    }

    @Override
    final int count() {
        if (!Boundary.isFast(host)) {meter.checkTime();}
        return host.size();
    }

    /** The iterator of the host notices changes itself, and some classes count all elements to know their size. */
    @Override
    final int changes() {
        return 0;
    }

    @Override
    final void lock() {}

    @Override
    final void unlock() {}

    @Override
    final Object[] elements() {
        int size = count();
        meter.object(size);
        Object[] result = new Object[size];
        int      i      = 0;
        for (Iterator<E> all = iterator(); all.hasNext(); ) {
            if (i == size) {throw changedInLoop();}
            result[i++] = all.next();
        }
        if (i != size) {throw changedInLoop();}
        return result;
    }

    @Override
    public final Iterator<E> iterator() {
        meter.step();
        meter.checkTime();
        return new Items<>(boundary, host.iterator(), Boundary.isFast(host));
    }

    @Override
    public final boolean contains(Object object) {
        for (Iterator<E> all = iterator(); all.hasNext(); ) {
            if (values.equal(object, all.next())) {return true;}
        }
        return false;
    }

    @Override
    public final boolean equalTo(Object object) {
        return false; // as most such classes of the JDK, by identity
    }

    @Override
    public final int hash() {
        return values.number(this);
    }

    @Override
    public final boolean add(E element) {
        throw HostView.readOnly();
    }

    @Override
    public final boolean addAll(Collection<? extends E> c) {
        throw HostView.readOnly();
    }

    @Override
    public final boolean remove(Object object) {
        throw HostView.readOnly();
    }

    @Override
    public final boolean removeAll(Collection<?> c) {
        throw HostView.readOnly();
    }

    @Override
    public final boolean retainAll(Collection<?> c) {
        throw HostView.readOnly();
    }

    @Override
    public final boolean removeIf(Predicate<? super E> filter) {
        throw HostView.readOnly();
    }

    @Override
    public final void clear() {
        throw HostView.readOnly();
    }

    static final class Items<E> extends ScriptIterator<E> {
        private final Boundary    boundary;
        private final Iterator<?> host;
        private final boolean     isFast;

        Items(Boundary boundary, Iterator<?> host, boolean isFast) {
            super(boundary.meter);
            boundary.meter.object(5);
            this.boundary = boundary;
            this.host     = host;
            this.isFast   = isFast;
        }

        @Override
        public boolean hasNext() {
            return host.hasNext();
        }

        @Override
        @SuppressWarnings("unchecked")
        public E next() {
            boundary.meter.step();
            if (!isFast) {boundary.meter.checkTime();}
            return (E) boundary.enter(host.next());
        }

        @Override
        public void remove() {
            throw HostView.readOnly();
        }
    }
}
