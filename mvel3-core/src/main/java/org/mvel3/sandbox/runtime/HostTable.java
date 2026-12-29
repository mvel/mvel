package org.mvel3.sandbox.runtime;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A map or set of the host, for reading, and if the policy allows it, for changing. What is asked for is looked up by the host's own collection, so one that ignores case does so here as well.
 *
 * <p>There the methods of the key that is asked for run, which {@link Boundary#key} has checked. In a few cases methods of the host's own keys would run too, without a grant. Then this class goes through the
 * keys and compares them itself.
 *
 * <p>A script can choose keys with equal hashes, on which a map of the JDK gets very slow and stays so. It copes if all keys are of one class that has an order of its own. So a script can change only an exact
 * class of the JDK, whose keys are all of one simple class.
 *
 * <p>As in {@link ChangingHostList}, all code of the script runs first, then all is charged, and then the host's collection is changed.
 */
abstract class HostTable<K, V> extends ScriptMap<K, V> implements HostView {

    final Boundary boundary;

    /** The view of the same collection for reading, if this one is for changing; else null. */
    private final HostTable<?, ?> reading;

    /** The class of all keys, and the size for which it was found out. If the size is another one, somebody else has changed the collection. */
    private Class<?> keyClass;
    private int      keysSeen = -1;
    /** What {@link Meter#turns()} was then. An evaluation inside or outside of this one can have put in others. */
    private int      turnSeen;

    HostTable(Boundary boundary, HostTable<?, ?> reading) {
        super(boundary.values);
        this.boundary = boundary;
        this.reading  = reading;
    }

    @Override
    public final boolean isForChanging() {
        return reading != null;
    }

    /** The value for a key, not yet entered, or {@link #NOTHING}. */
    abstract Object valueInHost(Object key);

    abstract boolean isInHost(Object key);

    abstract int sizeInHost();

    /** The keys themselves. */
    abstract Set<?> keysInHost();

    /** Puts what has left already. For a set the value has no meaning. */
    abstract void putInHost(Object key, Object value);

    abstract void removeInHost(Object key);

    abstract void clearHost();

    static final Object NOTHING = new Object();

    /** Of two elements it asks the second one whether it is equal to what is searched. */
    private static final Class<?> SET_OF_TWO = Set.of(1, 2).getClass();
    /** What {@code Hashtable.keySet()} gives, and a Hashtable asks its own keys. */
    private static final Class<?> SYNCHRONIZED_SET = Collections.synchronizedSet(Set.of()).getClass();

    @Override
    final int count() {
        if (!Boundary.isFast(host())) {meter.checkTime();}
        return sizeInHost();
    }

    /** The iterator of the host notices changes itself, and some classes count all entries to know their size. */
    @Override
    final int changes() {
        return host() instanceof ConcurrentHashMap ? 0 : changes; // that one can be changed in a loop
    }

    @Override
    final Node<K, V> find(Object key) {
        if (isSearchedHere(key)) {return search(key);}
        int    size  = sizeInHost();
        Object value = ask(key, this::valueInHost, NOTHING);
        lastPlace = size + 1L; // to notice whether the host adds or removes something before we do
        return value == NOTHING ? null : new HostNode<>(this, key, value, null);
    }

    /** Asks the host only whether the key is there, since its {@code get} can do more, such as load a value or change the order. */
    @Override
    final boolean has(Object key) {
        return isSearchedHere(key) ? search(key) != null : ask(key, this::isInHost, false);
    }

    private <T> T ask(Object key, java.util.function.Function<Object, T> question, T ifImpossible) {
        Object  asked    = boundary.key(key);
        boolean isSorted = host() instanceof SortedMap || host() instanceof SortedSet;
        if (Values.isPlain(key) || !isSorted) {values.hash(key);} // charges what the host's collection does with it
        meter.checkTime();
        try {
            return question.apply(asked);
        } catch (ClassCastException | NullPointerException e) {
            if (host().getClass().getClassLoader() != null) {throw e;}
            return ifImpossible; // a collection of the JDK that cannot have such a key
        }
    }

    /** Whether the host's collection would call methods of its own keys, or of what is in them. */
    private boolean isSearchedHere(Object key) {
        return hasSetInside(key) || host().getClass() == SET_OF_TWO || host().getClass() == SYNCHRONIZED_SET || host() instanceof Hashtable;
    }

    /** The equals of a set, map or entry of the JDK calls that of the other one's elements. */
    private boolean hasSetInside(Object key) {
        if (Values.isPlain(key)) {return false;}
        if (key instanceof Set || key instanceof Map || key instanceof Map.Entry) {return true;}
        if (key instanceof java.util.Optional<?> optional) {return optional.isPresent() && isDeep(() -> hasSetInside(optional.get()));}
        return key instanceof ScriptList<?> list && isDeep(() -> {
            for (Object element : list.elements()) {
                meter.step();
                if (hasSetInside(element)) {return true;}
            }
            return false;
        });
    }

    private boolean isDeep(java.util.function.BooleanSupplier code) {
        meter.enter();
        try {
            return code.getAsBoolean();
        } finally {
            meter.exit();
        }
    }

    private Node<K, V> search(Object key) {
        lastPlace = UNKNOWN;
        for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {
            Node<K, V> node = all.next();
            if (values.equal(key, node.key)) {return node;}
        }
        return null;
    }

    /** An entry of the host's collection. */
    private static final class HostNode<K, V> extends Node<K, V> {
        /** The value as the host has it. */
        private       Object           raw;
        /** The host's own entry, if this one came from a loop and shows changes. Else null. */
        private final Entry<?, Object> entry;

        HostNode(HostTable<K, V> table, Object key, Object raw, Entry<?, Object> entry) {
            super(table, key, 0, table.boundary.enter(raw));
            table.meter.object(9);
            this.raw   = raw;
            this.entry = entry;
        }

        /** As in Java, an entry shows what was put into the map after it was read. A {@code TreeMap} can use an entry for another key later. */
        @Override
        Object value() {
            if (entry != null && entry.getKey() == key) {
                Object now = entry.getValue();
                if (now != raw) {
                    value = ((HostTable<K, V>) map).boundary.enter(now);
                    raw   = now;
                }
            }
            return value;
        }
    }

    /** The entries, one by one, from the iterator of the host. */
    abstract static class Nodes<T, K, V> implements Iterator<Node<K, V>> {
        private final Iterator<T> host;
        private final Meter       meter;
        private final boolean     isFast;

        Nodes(HostTable<K, V> table, Iterator<T> host) {
            this.table  = table;
            this.host   = host;
            this.meter  = table.meter;
            this.isFast = Boundary.isFast(table.host());
            meter.checkTime(); // a map that was large once has a large table to go through
        }

        abstract Node<K, V> node(T next);

        private final HostTable<K, V> table;
        private       Object          key;

        @Override
        public boolean hasNext() {
            return host.hasNext();
        }

        @Override
        public Node<K, V> next() {
            meter.step();
            if (!isFast) {meter.checkTime();}
            Node<K, V> next = node(host.next());
            key = next.key;
            return next;
        }

        @Override
        public void remove() {
            table.checkChange();
            Class<?> type = checkKey(key, table.keyClass());
            table.chargeChange(key);
            host.remove();
            table.changed(type);
        }
    }

    // Changing

    private static final Set<Class<?>> CHANGEABLE = Set.of(HashMap.class, LinkedHashMap.class, ConcurrentHashMap.class, TreeMap.class, HashSet.class, LinkedHashSet.class, TreeSet.class);

    @Override
    final void checkChange() {
        if (reading == null) {throw HostView.readOnly();}
        if (locks > 0 || reading.locks > 0) {throw ScriptCollection.inUse();}
        Object host = host();
        if (!CHANGEABLE.contains(host.getClass())) {
            throw refused("only a HashMap, LinkedHashMap, ConcurrentHashMap, TreeMap, HashSet, LinkedHashSet or TreeSet can be changed, not a " + host.getClass().getName());
        }
        if (host instanceof SortedMap<?, ?> map && map.comparator() != null || host instanceof SortedSet<?> set && set.comparator() != null) {throw refused("one with a comparator of its own cannot be changed");}
    }

    private static SecurityException refused(String why) {
        return new SecurityException("A script cannot change this map or set of the application: " + why + ". Grant a method of the application that does it");
    }

    private static Class<?> simpleClass(Object key) {
        if (key instanceof Enum<?> constant) {return constant.getDeclaringClass();}
        if (key instanceof String || key instanceof Integer || key instanceof Long || key instanceof java.util.UUID) {return key.getClass();}
        throw refused("its keys or elements must be String, Integer, Long, UUID or enum constants, not " + (key == null ? "null" : key.getClass().getName()));
    }

    /**
     * Checks a key that is to be added, removed or gets another value.
     *
     * @param known the class of the keys before it, or null if there is none
     * @return the class of all keys
     */
    private static Class<?> checkKey(Object key, Class<?> known) {
        Class<?> type = simpleClass(key);
        if (known != null && type != known) {throw refused("all its keys or elements must be of one class, but there are " + known.getName() + " and " + type.getName());}
        return type;
    }

    /** The class of the keys that are there, or null if there is none. */
    private Class<?> keyClass() {
        int size = sizeInHost();
        if (size == keysSeen && meter.turns() == turnSeen) {return keyClass;}
        meter.steps(size);
        meter.checkTime();
        Class<?> found = null;
        for (Object key : keysInHost()) {
            if (key != null) {found = checkKey(key, found);}
        }
        keyClass = found;
        keysSeen = size;
        turnSeen = meter.turns();
        return found;
    }

    private void changed(Class<?> type) {
        changes++;
        meter.takeTurn();
        turnSeen = meter.turns();
        keysSeen = sizeInHost();
        keyClass = keysSeen == 0 ? null : type;
    }

    /** The value as it goes into the host's collection. Refuses what that would refuse in the middle of a change. */
    private Object leave(Object value) {
        Object left = boundary.store(value, Object.class);
        if (left == null && host() instanceof ConcurrentHashMap) {throw new NullPointerException("This map cannot have null as a value");}
        return left;
    }

    private void chargeChange(Object key) {
        meter.steps(4);
        values.hash(key);
    }

    private void checkPlace(long place) {
        if (place != UNKNOWN && place != sizeInHost() + 1L) {throw ScriptCollection.changedInLoop();}
    }

    @Override
    final Object insert(Object key, long place, Object value) {
        Object left = leave(value); // can run code of the script
        Object seen = boundary.enter(left);
        meter.object(9);
        Class<?> type = checkKey(key, keyClass());
        chargeChange(key);
        checkPlace(place);
        if (isInHost(key)) {throw ScriptCollection.changedInLoop();}
        putInHost(key, left);
        changed(type);
        return seen;
    }

    @Override
    final void delete(Node<K, V> node, long place) {
        Class<?> type = checkKey(node.key, keyClass());
        chargeChange(node.key);
        checkPlace(place);
        checkIsThere(node);
        removeInHost(node.key);
        changed(type);
    }

    /** Code of the script, or an evaluation inside this one, can have changed the entry by way of the host. */
    private void checkIsThere(Object node) {
        HostNode<?, ?> known = (HostNode<?, ?>) node;
        Object         now   = valueInHost(known.key);
        if (now != known.raw) {throw ScriptCollection.changedInLoop();}
    }

    /** What stays the same goes back as it was, so that a collection of the host in it is not replaced by a copy. */
    private Object leaveFor(HostNode<?, ?> node, Object value) {
        return value == node.value && !Boundary.holdsArray(value) ? node.raw : leave(value);
    }

    @Override
    final Object replace(Node<K, V> node, Object value) {
        HostNode<K, V> known = (HostNode<K, V>) node;
        Object         left  = leaveFor(known, value);
        Object         seen  = left == known.raw ? value : boundary.enter(left);
        checkKey(known.key, keyClass());
        chargeChange(known.key);
        if (!isInHost(known.key)) {throw ScriptCollection.changedInLoop();}
        if (known.entry != null && known.entry.getKey() == known.key) {
            known.entry.setValue(left); // a put could change the order, if the last used is at the end
            if (!(host() instanceof LinkedHashMap) && valueInHost(known.key) != left) {putInHost(known.key, left);} // a HashMap with many equal hashes makes new entries
        } else {
            putInHost(known.key, left);
        }
        known.raw   = left;
        known.value = seen;
        return seen;
    }

    @Override
    final void replaceEach(Object[] nodes, Object[] replaced) {
        meter.object(nodes.length);
        Object[] left = new Object[nodes.length];
        for (int i = 0; i < nodes.length; i++) {left[i] = leaveFor((HostNode<?, ?>) nodes[i], replaced[i]);}
        Class<?> type = keyClass();
        if (sizeInHost() != nodes.length) {throw ScriptCollection.changedInLoop();}
        for (int i = 0; i < nodes.length; i++) {
            HostNode<?, ?> node = (HostNode<?, ?>) nodes[i];
            checkKey(node.key, type);
            chargeChange(node.key);
            checkIsThere(node);
        }
        for (int i = 0; i < nodes.length; i++) {putInHost(((HostNode<?, ?>) nodes[i]).key, left[i]);}
    }

    /** For {@code putAll} and {@code addAll}: all or nothing. */
    final boolean insertAll(Object[] keys, Object[] added) {
        meter.object(added.length);
        Object[] left = new Object[added.length];
        for (int i = 0; i < keys.length; i++) {left[i] = leave(added[i]);}
        Class<?> type = keyClass();
        for (int i = 0; i < keys.length; i++) {
            type = checkKey(keys[i], type);
            chargeChange(keys[i]);
            meter.object(9);
        }
        int size = sizeInHost();
        for (int i = 0; i < keys.length; i++) {putInHost(keys[i], left[i]);}
        boolean isLarger = sizeInHost() != size;
        if (isLarger) {changed(type);}
        return isLarger;
    }

    @Override
    public final void putAll(Map<? extends K, ? extends V> map) {
        meter.step();
        checkChange();
        Object[] entries = known(map).entries();
        meter.object(2L * entries.length);
        Object[] keys  = new Object[entries.length];
        Object[] added = new Object[entries.length];
        for (int i = 0; i < entries.length; i++) {
            keys[i]  = ((ScriptEntry<?, ?>) entries[i]).key;
            added[i] = ((ScriptEntry<?, ?>) entries[i]).value();
        }
        insertAll(keys, added);
    }

    @Override
    final void deleteMarked(boolean[] marks, Object[] nodes) {
        Class<?> type = keyClass();
        meter.steps(marks.length);
        if (sizeInHost() != marks.length) {throw ScriptCollection.changedInLoop();}
        for (int i = 0; i < marks.length; i++) {
            if (!marks[i]) {continue;}
            Object key = ((HostNode<?, ?>) nodes[i]).key;
            checkKey(key, type);
            chargeChange(key);
            checkIsThere(nodes[i]);
        }
        for (int i = 0; i < marks.length; i++) {
            if (marks[i]) {removeInHost(((HostNode<?, ?>) nodes[i]).key);}
        }
        changed(type);
    }

    @Override
    final void deleteAll() {
        int size = sizeInHost();
        if (size == 0) {return;} // a ConcurrentHashMap that was large once would go through its whole table each time
        meter.steps(size >> 4);
        meter.checkTime();
        clearHost();
        changed(null);
        keysSeen = -1;
    }

    static final class OfMap<K, V> extends HostTable<K, V> {

        private final Map<Object, Object> host;

        OfMap(Boundary boundary, Map<Object, Object> host, HostTable<?, ?> reading) {
            super(boundary, reading);
            this.host = host;
        }

        @Override
        public Map<?, ?> host() {
            return host;
        }

        @Override
        int sizeInHost() {
            return host.size();
        }

        @Override
        Object valueInHost(Object key) {
            Object value = host.get(key);
            return value == null && !host.containsKey(key) ? NOTHING : value;
        }

        @Override
        boolean isInHost(Object key) {
            return host.containsKey(key);
        }

        @Override
        Set<?> keysInHost() {
            return host.keySet();
        }

        @Override
        void putInHost(Object key, Object value) {
            host.put(key, value);
        }

        @Override
        void removeInHost(Object key) {
            host.remove(key);
        }

        @Override
        void clearHost() {
            host.clear();
        }

        @Override
        Iterator<Node<K, V>> nodes() {
            return entries(host);
        }

        private <A, B> Iterator<Node<K, V>> entries(Map<A, B> map) {
            return new Nodes<Entry<A, B>, K, V>(this, map.entrySet().iterator()) {
                @Override
                Node<K, V> node(Entry<A, B> next) {
                    Object value = next.getValue();
                    return new HostNode<>(OfMap.this, boundary.enter(next.getKey()), value, CHANGEABLE.contains(host.getClass()) ? cast(next) : null);
                }
            };
        }
    }

    static final class OfSet<E> extends HostTable<E, Object> {

        private final Set<Object> host;

        OfSet(Boundary boundary, Set<Object> host, HostTable<?, ?> reading) {
            super(boundary, reading);
            this.host = host;
        }

        @Override
        public Set<?> host() {
            return host;
        }

        @Override
        int sizeInHost() {
            return host.size();
        }

        @Override
        Object valueInHost(Object key) {
            return host.contains(key) ? Boolean.TRUE : NOTHING;
        }

        @Override
        boolean isInHost(Object key) {
            return host.contains(key);
        }

        @Override
        Set<?> keysInHost() {
            return host;
        }

        @Override
        void putInHost(Object key, Object value) {
            host.add(key);
        }

        @Override
        void removeInHost(Object key) {
            host.remove(key);
        }

        @Override
        void clearHost() {
            host.clear();
        }

        @Override
        Iterator<Node<E, Object>> nodes() {
            return elements(host);
        }

        private <A> Iterator<Node<E, Object>> elements(Set<A> set) {
            return new Nodes<A, E, Object>(this, set.iterator()) {
                @Override
                Node<E, Object> node(A next) {
                    return new HostNode<>(OfSet.this, boundary.enter(next), Boolean.TRUE, null);
                }
            };
        }
    }
}
