package org.mvel3.sandbox.runtime;

import java.util.Iterator;
import java.util.Objects;
import java.util.function.Consumer;

/** Each iterator that a script can get. */
abstract class ScriptIterator<E> implements Iterator<E> {

    private final Meter meter;

    ScriptIterator(Meter meter) {
        this.meter = meter;
    }

    final Meter meter() {
        return meter;
    }

    @Override
    public final void forEachRemaining(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        meter.step();
        while (hasNext()) {action.accept(next());}
    }
}
