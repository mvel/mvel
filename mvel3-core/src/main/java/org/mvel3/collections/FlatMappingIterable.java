package org.mvel3.collections;

import java.util.Collections;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.function.Function;

final class FlatMappingIterable<T, R> implements MvelIterable<R> {

    private final Iterable<T> source;
    private final Function<T, Iterable<R>> mapper;

    FlatMappingIterable(Iterable<T> source, Function<T, Iterable<R>> mapper) {
        this.source = source;
        this.mapper = mapper;
    }

    @Override
    public Iterator<R> iterator() {
        return new Iterator<>() {
            private final Iterator<T> outer = source.iterator();
            private Iterator<R> inner = Collections.emptyIterator();

            @Override
            public boolean hasNext() {
                while (!inner.hasNext() && outer.hasNext()) {
                    inner = mapper.apply(outer.next()).iterator();
                }
                return inner.hasNext();
            }

            @Override
            public R next() {
                if (!hasNext()) throw new NoSuchElementException();
                return inner.next();
            }
        };
    }
}
