package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.runtime.ScriptMap.Node;

import java.util.Set;

/** The keys of a map, and the base of the sets. */
class KeySet<E> extends MapPart<E> implements Set<E> {

    KeySet(ScriptMap<E, ?> map) {
        super(map);
    }

    @Override
    final Object part(Node<Object, Object> node) {
        return node.key;
    }

    @Override
    final boolean hasPart(Object key) {
        return map.has(key);
    }

    @Override
    final Node<Object, Object> findPart(Object key) {
        return map.find(key);
    }

    /** What {@code Set.of}, {@code emptySet} and {@code singleton} give. */
    static final class Fixed<E> extends KeySet<E> {

        /**
         * @param refusesNull as {@code Set.of} does, also when it is asked for null
         * @param isUnique    whether an element that comes twice is a mistake
         */
        Fixed(Values values, Object[] elements, boolean refusesNull, boolean isUnique) {
            super(new FixedMap<>(values, withValues(values, elements), refusesNull, isUnique));
        }

        private static Object[] withValues(Values values, Object[] elements) {
            values.meter.object(2L * elements.length);
            values.meter.bulk(elements.length);
            Object[] result = new Object[2 * elements.length];
            for (int i = 0; i < elements.length; i++) {
                result[2 * i]     = elements[i];
                result[2 * i + 1] = Boolean.TRUE;
            }
            return result;
        }
    }
}
