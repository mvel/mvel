package org.mvel3.collections;

import java.util.Iterator;

final class DroppingIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final int count;

    DroppingIterable(Iterable<T> source, int count) {
        this.source = source;
        this.count = count;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        int skip = count;
        while (skip > 0 && delegate.hasNext()) { delegate.next(); skip--; }
        return delegate;
    }
}
