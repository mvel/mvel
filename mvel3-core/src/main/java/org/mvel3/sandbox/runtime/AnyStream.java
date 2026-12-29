package org.mvel3.sandbox.runtime;

import java.util.Iterator;
import java.util.Spliterator;
import java.util.stream.BaseStream;

/** Each stream that a script can get. What it does is in {@link Pipe}; the subclasses only convert. */
abstract class AnyStream<T, S extends BaseStream<T, S>> implements BaseStream<T, S> {

    final Pipe pipe;

    AnyStream(Pipe pipe) {
        this.pipe = pipe;
    }

    // What a script cannot call. Nor does anything else, as these streams are not given to the JDK or the host.

    @Override
    public Iterator<T> iterator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Spliterator<T> spliterator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public final boolean isParallel() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public final S sequential() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public final S parallel() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public final S onClose(Runnable action) {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public final void close() {
        throw ScriptCollection.notAvailable();
    }
}
