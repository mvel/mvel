package org.mvel3.collections;

import java.util.Iterator;
import java.util.NoSuchElementException;

final class TakingIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final int limit;

    TakingIterable(Iterable<T> source, int limit) {
        this.source = source;
        this.limit = limit;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private int remaining = limit;

            @Override
            public boolean hasNext() { return remaining > 0 && delegate.hasNext(); }

            @Override
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                remaining--;
                return delegate.next();
            }
        };
    }
}
