package org.mvel3.sandbox.runtime;

import java.util.Objects;

/** A map that cannot be changed: {@code Map.of}, {@code singletonMap} and the like. Each attempt is refused, also one that would change nothing. */
final class FixedMap<K, V> extends TableMap<K, V> {

    private final boolean refusesNull;
    private       boolean isFinished;

    /**
     * @param keysAndValues in turn
     * @param refusesNull   as {@code Map.of} does, also when it is asked for null
     * @param isUnique      whether a key that comes twice is a mistake
     */
    FixedMap(Values values, Object[] keysAndValues, boolean refusesNull, boolean isUnique) {
        super(values);
        this.refusesNull = refusesNull;
        for (int i = 0; i < keysAndValues.length; i += 2) {
            Object key   = keysAndValues[i];
            Object value = keysAndValues[i + 1];
            if (refusesNull) {
                Objects.requireNonNull(key);
                Objects.requireNonNull(value);
            }
            Node<K, V> node = lookUp(key);
            if (node == null) {
                insert(key, lastPlace, value);
            } else if (isUnique) {
                throw new IllegalArgumentException("A key is there twice");
            } else {
                node.value = value;
            }
        }
        isFinished = true;
    }

    @Override
    boolean refusesNull() {
        return refusesNull;
    }

    @Override
    void checkChange() {
        if (isFinished) {throw new UnsupportedOperationException("This map cannot be changed");}
        super.checkChange();
    }
}
