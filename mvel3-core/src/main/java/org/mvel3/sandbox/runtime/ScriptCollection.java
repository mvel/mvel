package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.Objects;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.stream.Stream;

/**
 * A collection as a script sees it. It behaves like that of the JDK, but charges its work, and cannot be changed while one of its own methods goes through it.
 *
 * <p>Each method charges first, then runs code of the script, then changes something. So a limit or an exception leaves the collection as it was.
 */
abstract class ScriptCollection<E> implements Collection<E>, ScriptValue {

    final Values values;
    final Meter  meter;

    ScriptCollection(Values values) {
        this.values = values;
        this.meter  = values.meter;
    }

    @Override
    public final Values session() {
        return values;
    }

    /** The number of elements, not charged. */
    abstract int count();

    /** Goes up with each change of the number or order of the elements. */
    abstract int changes();

    /** From here to {@link #unlock()} no change is possible. Can be nested. */
    abstract void lock();

    abstract void unlock();

    /** Copies the elements to a new array, and charges that. */
    abstract Object[] elements();

    /** What a method gets as argument is a collection of a script too. Anything else would be code of the host. */
    static ScriptCollection<?> known(Collection<?> argument) {
        if (Objects.requireNonNull(argument) instanceof ScriptCollection<?> collection) {return collection;}
        throw new SecurityException(argument.getClass().getName() + " is not a collection of this script");
    }

    @Override
    public int size() {
        meter.step();
        return count();
    }

    @Override
    public boolean isEmpty() {
        return size() == 0;
    }

    @Override
    public Object[] toArray() {
        meter.step();
        return elements();
    }

    @Override
    public boolean containsAll(Collection<?> c) {
        ScriptCollection<?> other = known(c);
        meter.step();
        lock();
        other.lock();
        try {
            for (Object element : other.elements()) {
                if (!contains(element)) {return false;}
            }
            return true;
        } finally {
            other.unlock();
            unlock();
        }
    }

    /** Like a loop, so elements can be replaced meanwhile, but not added or removed. */
    @Override
    public void forEach(Consumer<? super E> action) {
        ScriptObjects.function(action);
        meter.step();
        int expected = changes();
        for (Iterator<E> all = iterator(); all.hasNext(); ) {
            action.accept(all.next());
            checkChanges(expected);
        }
    }

    static IllegalStateException inUse() {
        return new IllegalStateException("A collection cannot be changed while one of its methods goes through it");
    }

    final void checkChanges(int expected) {
        if (changes() != expected) {throw changedInLoop();}
    }

    static ConcurrentModificationException changedInLoop() {
        return new ConcurrentModificationException("The collection was changed while a loop goes through it");
    }

    @Override
    public final boolean equals(Object other) {
        return values.equal(this, other);
    }

    @Override
    public final int hashCode() {
        return values.hash(this);
    }

    @Override
    public final String toString() {
        return values.text(this);
    }

    @Override
    public void print(Text out) {
        lock();
        try {
            out.add("[");
            String separator = "";
            for (Object element : elements()) {
                out.add(separator);
                if (element == this) {
                    out.add("(this Collection)");
                } else {
                    values.print(element, out);
                }
                separator = ", ";
            }
            out.add("]");
        } finally {
            unlock();
        }
    }

    // What a script cannot call. Nor does anything else, as collections of a script are not given to the JDK or the host.

    static UnsupportedOperationException notAvailable() {
        return new UnsupportedOperationException("Not available in a sandboxed script");
    }

    @Override
    public <T> T[] toArray(T[] a) {
        throw notAvailable();
    }

    @Override
    public <T> T[] toArray(IntFunction<T[]> generator) {
        throw notAvailable();
    }

    @Override
    public Spliterator<E> spliterator() {
        throw notAvailable();
    }

    /** Not built yet. */
    @Override
    public Stream<E> stream() {
        throw notAvailable();
    }

    @Override
    public Stream<E> parallelStream() {
        throw notAvailable();
    }
}
