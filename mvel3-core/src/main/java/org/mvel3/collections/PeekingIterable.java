package org.mvel3.collections;

import java.util.Iterator;
import java.util.function.Consumer;

final class PeekingIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final Consumer<T> action;

    PeekingIterable(Iterable<T> source, Consumer<T> action) {
        this.source = source;
        this.action = action;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() { return delegate.hasNext(); }

            @Override
            public T next() {
                T val = delegate.next();
                action.accept(val);
                return val;
            }
        };
    }
}
