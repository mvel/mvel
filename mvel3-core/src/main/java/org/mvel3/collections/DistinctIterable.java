package org.mvel3.collections;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.NoSuchElementException;
import java.util.Set;

final class DistinctIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;

    DistinctIterable(Iterable<T> source) { this.source = source; }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private final Iterator<T> delegate = source.iterator();
            private final Set<T> seen = new LinkedHashSet<>();
            private T next;
            private boolean hasNext;

            { advance(); }

            private void advance() {
                while (delegate.hasNext()) {
                    T candidate = delegate.next();
                    if (seen.add(candidate)) { next = candidate; hasNext = true; return; }
                }
                hasNext = false;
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
