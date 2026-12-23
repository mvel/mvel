package org.mvel3.collections;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/** @experimental Caching wrapper — elements evaluated at most once. */
final class MemoizingIterable<T> implements MvelIterable<T> {

    private final Iterable<T> source;
    private final List<T> cache = new ArrayList<>();
    private Iterator<T> sourceIterator;
    private boolean exhausted;

    MemoizingIterable(Iterable<T> source) {
        this.source = source;
    }

    @Override
    public MvelIterable<T> memoize() {
        return this;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private int index = 0;

            @Override
            public boolean hasNext() {
                if (index < cache.size()) return true;
                return ensureAvailable();
            }

            @Override
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return cache.get(index++);
            }

            private boolean ensureAvailable() {
                synchronized (cache) {
                    if (index < cache.size()) return true;
                    if (exhausted) return false;
                    if (sourceIterator == null) {
                        sourceIterator = source.iterator();
                    }
                    if (sourceIterator.hasNext()) {
                        cache.add(sourceIterator.next());
                        return true;
                    }
                    exhausted = true;
                    return false;
                }
            }
        };
    }
}
