package org.mvel3.sandbox;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

final class Sets {

    private Sets() {}

    /** An unmodifiable copy in the order of the enum, which is the same on each run, unlike that of {@link Set#copyOf}. */
    static <E extends Enum<E>> Set<E> ordered(Class<E> type, Collection<E> values) {
        EnumSet<E> copy = EnumSet.noneOf(type);
        copy.addAll(values);
        return Collections.unmodifiableSet(copy);
    }
}
