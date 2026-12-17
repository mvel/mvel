package org.mvel3.collections;

import java.util.Iterator;
import java.util.NoSuchElementException;

final class ArrayIterable<T> implements MvelIterable<T> {

    static final ArrayIterable<?> EMPTY = new ArrayIterable<>(new Object[0]);

    private final T[] elements;

    @SuppressWarnings("unchecked")
    ArrayIterable(Object[] elements) {
        this.elements = (T[]) elements;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private int index = 0;

            @Override
            public boolean hasNext() { return index < elements.length; }

            @Override
            public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                return elements[index++];
            }
        };
    }
}
