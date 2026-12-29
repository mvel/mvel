package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * All that maps have in common. What they differ in is how a key is found, and in which order the entries come.
 *
 * <p>As for {@link ScriptCollection}: a method charges first, then runs code of the script, then changes something, and the map cannot be changed in between.
 * Only {@code putAll} makes many changes, one after the other.
 */
abstract class ScriptMap<K, V> implements Map<K, V>, ScriptValue {

    @Override
    public final Values session() {
        return values;
    }

    /** An entry in its map. */
    static class Node<K, V> extends ScriptEntry<K, V> {
        final ScriptMap<K, V> map;
        final int             hash;
        Node<K, V>            nextInBucket;
        Node<K, V>            before;
        Node<K, V>            after;

        Node(ScriptMap<K, V> map, Object key, int hash, Object value) {
            super(map.values, key, value);
            this.map  = map;
            this.hash = hash;
        }

        @Override
        public V setValue(V value) {
            V old = getValue();
            map.checkChange();
            map.replace(this, value);
            return old;
        }
    }

    final Values values;
    final Meter  meter;
    int          changes;
    int          locks;

    static final long UNKNOWN = 0;

    /**
     * Where the last search ended: a hash or a way through a tree. An entry has to be added or removed there, without searching again, since the key can have changed meanwhile.
     * To be read before any code of the script runs, as that can look for something else.
     */
    long lastPlace;

    private KeySet<K>               keySet;
    private MapPart.OfValues<V>     allValues;
    private MapPart.OfEntries<K, V> entrySet;

    ScriptMap(Values values) {
        this.values = values;
        this.meter  = values.meter;
        meter.object(10);
    }

    /** Goes up with each change of the number of entries. */
    int changes() {
        return changes;
    }

    /** The number of entries, not charged. */
    abstract int count();

    /** Charges each comparison. Can run code of the script, so the map has to be locked. Null if there is none. */
    abstract Node<K, V> find(Object key);

    /** Whether {@link #find} would find it. */
    boolean has(Object key) {
        return find(key) != null;
    }

    /**
     * Adds a key that {@link #find} did not find. Charges first.
     *
     * @param place what {@link #lastPlace} was after that
     * @return the value as it is found there from now on
     */
    abstract Object insert(Object key, long place, Object value);

    /**
     * Charges first.
     *
     * @param place what {@link #lastPlace} was after the entry was found, or {@link #UNKNOWN}
     */
    abstract void delete(Node<K, V> node, long place);

    /**
     * Replaces the value of an entry that was found.
     *
     * @return the value as it is found there from now on
     */
    Object replace(Node<K, V> node, Object value) {
        node.value = value;
        return value;
    }

    /** The same for many. */
    void replaceEach(Object[] nodes, Object[] values) {
        for (int i = 0; i < nodes.length; i++) {((Node<?, ?>) nodes[i]).value = values[i];}
    }

    /**
     * Deletes those entries, in the order of {@link #nodes()}, that are marked. Charges first.
     *
     * @param nodes all entries, for a map of the host, else null
     */
    abstract void deleteMarked(boolean[] marks, Object[] nodes);

    abstract void deleteAll();

    /** All entries, neither charged nor checked. Its {@code remove} charges first. */
    abstract Iterator<Node<K, V>> nodes();

    /** {@code Map.of} does not even let one ask for null. */
    boolean refusesNull() {
        return false;
    }

    /** Throws if the map cannot be changed, or is locked. */
    void checkChange() {
        if (locks > 0) {throw ScriptCollection.inUse();}
    }

    @SuppressWarnings("unchecked")
    static <T> T cast(Object object) {
        return (T) object;
    }

    /** What a method gets as argument is a map of a script too. Anything else would be code of the host. */
    static ScriptMap<?, ?> known(Map<?, ?> argument) {
        if (Objects.requireNonNull(argument) instanceof ScriptMap<?, ?> map) {return map;}
        throw new SecurityException(argument.getClass().getName() + " is not a map of this script");
    }

    final Node<K, V> lookUp(Object key) {
        if (refusesNull()) {Objects.requireNonNull(key);}
        meter.step();
        locks++;
        try {
            return find(key);
        } finally {
            locks--;
        }
    }

    /** Runs code of the script while the map cannot be changed. */
    <T> T locked(java.util.function.Supplier<T> code) {
        locks++;
        try {
            return code.get();
        } finally {
            locks--;
        }
    }

    private V set(Node<K, V> node, Object value) {
        Object old = node.value;
        replace(node, value);
        return cast(old);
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
    public V get(Object key) {
        return getOrDefault(key, null);
    }

    @Override
    public V getOrDefault(Object key, V other) {
        Node<K, V> node = lookUp(key);
        return node == null ? other : cast(node.value);
    }

    @Override
    public boolean containsKey(Object key) {
        if (refusesNull()) {Objects.requireNonNull(key);}
        meter.step();
        return locked(() -> has(key));
    }

    @Override
    public boolean containsValue(Object value) {
        return values().contains(value);
    }

    @Override
    public V put(K key, V value) {
        checkChange();
        Node<K, V> node = lookUp(key);
        if (node != null) {return set(node, value);}
        insert(key, lastPlace, value);
        return null;
    }

    @Override
    public V putIfAbsent(K key, V value) {
        checkChange();
        Node<K, V> node = lookUp(key);
        if (node == null) {
            insert(key, lastPlace, value);
            return null;
        }
        return node.value == null ? set(node, value) : cast(node.value);
    }

    @Override
    public void putAll(Map<? extends K, ? extends V> map) {
        meter.step();
        checkChange();
        for (Object entry : known(map).entries()) {
            Node<K, V> node = cast(entry);
            put(cast(node.key), cast(node.value));
        }
    }

    /** All entries in an array, which is charged. */
    final Object[] entries() {
        return ((MapPart<?>) entrySet()).elements();
    }

    @Override
    public V remove(Object key) {
        checkChange();
        Node<K, V> node = lookUp(key);
        if (node == null) {return null;}
        delete(node, lastPlace);
        return cast(node.value);
    }

    @Override
    public boolean remove(Object key, Object value) {
        checkChange();
        Node<K, V> node  = lookUp(key);
        long       place = lastPlace;
        if (node == null || !locked(() -> values.equal(node.value, value))) {return false;}
        delete(node, place);
        return true;
    }

    @Override
    public V replace(K key, V value) {
        checkChange();
        Node<K, V> node = lookUp(key);
        return node == null ? null : set(node, value);
    }

    @Override
    public boolean replace(K key, V old, V value) {
        checkChange();
        Node<K, V> node = lookUp(key);
        if (node == null || !locked(() -> values.equal(node.value, old))) {return false;}
        replace(node, value);
        return true;
    }

    @Override
    public void clear() {
        meter.step();
        checkChange();
        deleteAll();
    }

    /** Stores what a function gave for a key; null removes the entry. */
    private V store(Node<K, V> node, K key, long place, V value) {
        if (value == null) {
            if (node != null) {delete(node, place);}
            return null;
        }
        return cast(node == null ? insert(key, place, value) : replace(node, value));
    }

    @Override
    public V computeIfAbsent(K key, Function<? super K, ? extends V> function) {
        checkChange();
        Objects.requireNonNull(function);
        Node<K, V> node = lookUp(key);
        if (node != null && node.value != null) {return cast(node.value);}
        long place = lastPlace;
        V    value = locked(() -> function.apply(key));
        return value == null ? null : store(node, key, place, value);
    }

    @Override
    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> function) {
        checkChange();
        Objects.requireNonNull(function);
        Node<K, V> node = lookUp(key);
        return node == null || node.value == null ? null : store(node, key, lastPlace, locked(() -> function.apply(key, cast(node.value))));
    }

    @Override
    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> function) {
        checkChange();
        Objects.requireNonNull(function);
        Node<K, V> node = lookUp(key);
        return store(node, key, lastPlace, locked(() -> function.apply(key, node == null ? null : cast(node.value))));
    }

    @Override
    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> function) {
        checkChange();
        Objects.requireNonNull(value);
        Objects.requireNonNull(function);
        Node<K, V> node = lookUp(key);
        return store(node, key, lastPlace, node == null || node.value == null ? value : locked(() -> function.apply(cast(node.value), value)));
    }

    /** Like a loop, so values can be replaced meanwhile. */
    @Override
    public void forEach(BiConsumer<? super K, ? super V> action) {
        Objects.requireNonNull(action);
        meter.step();
        int expected = changes();
        for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {
            Node<K, V> node = all.next();
            meter.step();
            action.accept(cast(node.key), cast(node.value));
            if (changes() != expected) {throw ScriptCollection.changedInLoop();}
        }
    }

    @Override
    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        Objects.requireNonNull(function);
        meter.step();
        checkChange();
        Object[] nodes = entries();
        meter.object(nodes.length);
        Object[] replaced = new Object[nodes.length];
        locks++;
        try {
            for (int i = 0; i < nodes.length; i++) {
                meter.step();
                Node<K, V> node = cast(nodes[i]);
                replaced[i] = function.apply(cast(node.key), cast(node.value));
            }
        } finally {
            locks--;
        }
        replaceEach(nodes, replaced);
    }

    @Override
    public Set<K> keySet() {
        meter.step();
        if (keySet == null) {keySet = new KeySet<>(this);}
        return keySet;
    }

    @Override
    public Collection<V> values() {
        meter.step();
        if (allValues == null) {allValues = new MapPart.OfValues<>(this);}
        return allValues;
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        meter.step();
        if (entrySet == null) {entrySet = new MapPart.OfEntries<>(this);}
        return entrySet;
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
        if (!(object instanceof ScriptMap<?, ?> other) || other.count() != count()) {return false;}
        locks++;
        other.locks++;
        try {
            for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {
                Node<K, V> node = all.next();
                if (node.key == null && other.refusesNull()) {return false;}
                Node<?, ?> found = other.find(node.key);
                if (found == null || !values.equal(node.value, found.value)) {return false;}
            }
            return true;
        } catch (ClassCastException | NullPointerException e) {
            return false; // as in Java: the other map cannot have such a key
        } finally {
            other.locks--;
            locks--;
        }
    }

    @Override
    public int hash() {
        locks++;
        try {
            int result = 0;
            for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {result += all.next().hash();}
            return result;
        } finally {
            locks--;
        }
    }

    @Override
    public void print(Text out) {
        locks++;
        try {
            out.add("{");
            String separator = "";
            for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {
                Node<K, V> node = all.next();
                out.add(separator);
                printPart(node.key, out);
                out.add("=");
                printPart(node.value, out);
                separator = ", ";
            }
            out.add("}");
        } finally {
            locks--;
        }
    }

    private void printPart(Object part, Text out) {
        if (part == this) {
            out.add("(this Map)");
        } else {
            values.print(part, out);
        }
    }
}
