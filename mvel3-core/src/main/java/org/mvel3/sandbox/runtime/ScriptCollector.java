package org.mvel3.sandbox.runtime;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collector;

/** What a script gets from {@code Collectors}. It can only pass it on: nothing but our own streams and collectors call it, and those do not use the methods of {@link Collector}. */
final class ScriptCollector implements Collector<Object, Object, Object> {

    private final Values                     values;
    private final Supplier<?>                start;
    private final BiConsumer<Object, Object> add;
    private final UnaryOperator<Object>      finish;

    /** Whether it collects in the collection that comes out, so that there is nothing to do at the end. Any collection of the script can then be gone on with, also one from before. */
    final boolean isDirect;

    /** @param add gets what {@code start} gave, and an element. What that is can only be known if nobody else can have changed it, or has to be checked */
    ScriptCollector(Values values, Supplier<?> start, BiConsumer<Object, Object> add, UnaryOperator<Object> finish, boolean isDirect) {
        this.values = values;
        this.start  = start;
        this.add    = add;
        this.finish = finish;
        this.isDirect = isDirect;
        values.meter.step();
        values.meter.object(20); // with its functions
    }

    /** Only one of this evaluation. */
    static ScriptCollector known(Values values, Collector<?, ?, ?> collector) {
        if (collector instanceof ScriptCollector ours && ours.values == values) {return ours;}
        throw new SecurityException(collector.getClass().getName() + " is not a collector of this script");
    }

    // Each takes a level of depth, as collectors can be put inside each other

    Object start() {
        values.meter.enter();
        try {
            values.meter.step();
            values.meter.object(12);
            return start.get();
        } finally {
            values.meter.exit();
        }
    }

    void add(Object state, Object element) {
        values.meter.enter();
        try {
            values.meter.step();
            add.accept(state, element);
        } finally {
            values.meter.exit();
        }
    }

    Object finish(Object state) {
        values.meter.enter();
        try {
            values.meter.step();
            return finish.apply(state);
        } finally {
            values.meter.exit();
        }
    }

    // Not for scripts

    @Override
    public Supplier<Object> supplier() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public BiConsumer<Object, Object> accumulator() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public BinaryOperator<Object> combiner() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Function<Object, Object> finisher() {
        throw ScriptCollection.notAvailable();
    }

    @Override
    public Set<Characteristics> characteristics() {
        throw ScriptCollection.notAvailable();
    }
}
