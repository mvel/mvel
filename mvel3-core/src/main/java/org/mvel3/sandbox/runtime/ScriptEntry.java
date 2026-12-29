package org.mvel3.sandbox.runtime;

import java.util.Map;

/** A key with a value. */
abstract class ScriptEntry<K, V> implements Map.Entry<K, V>, ScriptValue {

    final Values values;
    final Object key;
    Object       value;

    ScriptEntry(Values values, Object key, Object value) {
        this.values = values;
        this.key    = key;
        this.value  = value;
    }

    /** The value at this moment. An entry of a map of the host asks that. */
    Object value() {
        return value;
    }

    @Override
    public final Values session() {
        return values;
    }

    @Override
    @SuppressWarnings("unchecked")
    public K getKey() {
        values.meter.step();
        return (K) key;
    }

    @Override
    @SuppressWarnings("unchecked")
    public V getValue() {
        values.meter.step();
        return (V) value();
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
    public boolean equalTo(Object object) {
        return object instanceof ScriptEntry<?, ?> other && values.equal(key, other.key) && values.equal(value(), other.value());
    }

    @Override
    public int hash() {
        return values.hash(key) ^ values.hash(value());
    }

    @Override
    public void print(Text out) {
        values.print(key, out);
        out.add("=");
        values.print(value(), out);
    }

    /** What {@code Map.entry}, {@code Map.Entry.copyOf} and {@code firstEntry()} give. */
    static final class Fixed<K, V> extends ScriptEntry<K, V> {

        Fixed(Values values, Object key, Object value) {
            super(values, key, value);
            values.meter.object(3);
        }

        @Override
        public V setValue(V value) {
            throw new UnsupportedOperationException("This entry cannot be changed");
        }
    }
}
