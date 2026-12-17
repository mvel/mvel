package org.mvel3.collections;

import java.util.Iterator;
import java.util.function.Function;

final class MappingIterable<T, R> implements MvelIterable<R> {

    private final Iterable<T> source;
    private final Function<T, R> mapper;

    MappingIterable(Iterable<T> source, Function<T, R> mapper) {
        this.source = source;
        this.mapper = mapper;
    }

    @Override
    public Iterator<R> iterator() {
        Iterator<T> delegate = source.iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() { return delegate.hasNext(); }

            @Override
            public R next() { return mapper.apply(delegate.next()); }
        };
    }
}
