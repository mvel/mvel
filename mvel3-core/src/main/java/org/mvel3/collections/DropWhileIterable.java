package org.mvel3.collections;

import java.util.Collections;
import java.util.Iterator;
import java.util.function.Predicate;

final class DropWhileIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final Predicate<T> predicate;

    DropWhileIterable(Iterable<T> source, Predicate<T> predicate) {
        this.source = source;
        this.predicate = predicate;
    }

    @Override
    public Iterator<T> iterator() {
        Iterator<T> delegate = source.iterator();
        T first = null;
        boolean found = false;
        while (delegate.hasNext()) {
            T candidate = delegate.next();
            if (!predicate.test(candidate)) { first = candidate; found = true; break; }
        }
        if (!found) return Collections.emptyIterator();
        T firstElement = first;
        return new Iterator<>() {
            private boolean emittedFirst;

            @Override
            public boolean hasNext() { return !emittedFirst || delegate.hasNext(); }

            @Override
            public T next() {
                if (!emittedFirst) { emittedFirst = true; return firstElement; }
                return delegate.next();
            }
        };
    }
}
