package org.mvel3.sandbox.runtime;

import java.util.Collections;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;

/**
 * A map or set of the host, for reading. What is asked for is looked up by the host's own collection, so one that ignores case does so here as well.
 *
 * <p>There the methods of the key that is asked for run, which {@link Boundary#key} has checked. In a few cases methods of the host's own keys would run too, without a grant. Then this class goes through the
 * keys and compares them itself.
 */
abstract class HostTable<K, V> extends ScriptMap<K, V> implements HostView {

    final Boundary boundary;

    HostTable(Boundary boundary) {
        super(boundary.values);
        this.boundary = boundary;
    }

    /** The value for a key, not yet entered, or {@link #NOTHING}. */
    abstract Object valueInHost(Object key);

    abstract boolean isInHost(Object key);

    abstract int sizeInHost();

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
        return 0;
    }

    @Override
    final Node<K, V> find(Object key) {
        if (isSearchedHere(key)) {return search(key);}
        Object value = ask(key, this::valueInHost, NOTHING);
        return value == NOTHING ? null : node(key, boundary.enter(value));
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
        for (Iterator<Node<K, V>> all = nodes(); all.hasNext(); ) {
            Node<K, V> node = all.next();
            if (values.equal(key, node.key)) {return node;}
        }
        return null;
    }

    final Node<K, V> node(Object key, Object value) {
        meter.object(7);
        return new Node<>(this, key, 0, value);
    }

    /** The entries, one by one, from the iterator of the host. */
    abstract static class Nodes<T, K, V> implements Iterator<Node<K, V>> {
        private final Iterator<T> host;
        private final Meter       meter;
        private final boolean     isFast;

        Nodes(HostTable<K, V> table, Iterator<T> host) {
            this.host   = host;
            this.meter  = table.meter;
            this.isFast = Boundary.isFast(table.host());
            meter.checkTime(); // a map that was large once has a large table to go through
        }

        abstract Node<K, V> node(T next);

        @Override
        public boolean hasNext() {
            return host.hasNext();
        }

        @Override
        public Node<K, V> next() {
            meter.step();
            if (!isFast) {meter.checkTime();}
            return node(host.next());
        }

        @Override
        public void remove() {
            throw HostView.readOnly();
        }
    }

    @Override
    final void checkChange() {
        throw HostView.readOnly();
    }

    @Override
    final void insert(Object key, long place, Object value) {
        throw HostView.readOnly();
    }

    @Override
    final void delete(Node<K, V> node, long place) {
        throw HostView.readOnly();
    }

    @Override
    final void deleteMarked(boolean[] marks) {
        throw HostView.readOnly();
    }

    @Override
    final void deleteAll() {
        throw HostView.readOnly();
    }

    static final class OfMap<K, V> extends HostTable<K, V> {

        private final Map<?, ?> host;

        OfMap(Boundary boundary, Map<?, ?> host) {
            super(boundary);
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
        Iterator<Node<K, V>> nodes() {
            return entries(host);
        }

        private <A, B> Iterator<Node<K, V>> entries(Map<A, B> map) {
            return new Nodes<Entry<A, B>, K, V>(this, map.entrySet().iterator()) {
                @Override
                Node<K, V> node(Entry<A, B> next) {
                    return OfMap.this.node(boundary.enter(next.getKey()), boundary.enter(next.getValue()));
                }
            };
        }
    }

    static final class OfSet<E> extends HostTable<E, Object> {

        private final Set<?> host;

        OfSet(Boundary boundary, Set<?> host) {
            super(boundary);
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
        Iterator<Node<E, Object>> nodes() {
            return elements(host);
        }

        private <A> Iterator<Node<E, Object>> elements(Set<A> set) {
            return new Nodes<A, E, Object>(this, set.iterator()) {
                @Override
                Node<E, Object> node(A next) {
                    return OfSet.this.node(boundary.enter(next), Boolean.TRUE);
                }
            };
        }
    }
}
