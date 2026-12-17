package org.mvel3.collections;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Predicate;

final class TakeWhileIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final Predicate<T> predicate;

    TakeWhileIterable(Iterable<T> source, Predicate<T> predicate) {
        this.source = source;
        this.predicate = predicate;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private T next;
            private boolean hasNext;
            private boolean done;

            { advance(); }

            private void advance() {
                if (done) { hasNext = false; return; }
                if (delegate.hasNext()) {
                    T candidate = delegate.next();
                    if (predicate.test(candidate)) { next = candidate; hasNext = true; }
                    else { done = true; hasNext = false; }
                } else { hasNext = false; }
            }

            @Override
            public boolean hasNext() { return hasNext; }

            @Override
            public T next() {
                if (!hasNext) throw new NoSuchElementException();
                T result = next;
                advance();
                return result;
            }
        };
    }
}
