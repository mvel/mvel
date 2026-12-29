package org.mvel3.sandbox.runtime;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** A map or set of the host, for reading. What is asked for is looked up by the host's own collection, so one that ignores case does so here as well. */
abstract class HostTable<K, V> extends ScriptMap<K, V> implements HostView {

    final Boundary boundary;

    HostTable(Boundary boundary) {
        super(boundary.values);
        this.boundary = boundary;
    }

    /** The value for a key, not yet entered, or {@link #NOTHING}. */
    abstract Object lookUpInHost(Object key);

    static final Object NOTHING = new Object();

    @Override
    final int changes() {
        return count();
    }

    @Override
    final Node<K, V> find(Object key) {
        Object asked = boundary.key(key);
        values.hash(key); // charges what the host's collection does with it
        meter.checkTime();
        Object value;
        try {
            value = lookUpInHost(asked);
        } catch (ClassCastException | NullPointerException e) {
            if (host().getClass().getClassLoader() != null) {throw e;}
            return null; // a collection of the JDK that cannot have such a key
        }
        return value == NOTHING ? null : node(key, boundary.enter(value));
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
        }

        abstract Node<K, V> node(T next);

        @Override
        public boolean hasNext() {
            return host.hasNext();
        }

        @Override
        public Node<K, V> next() {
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
        int count() {
            return host.size();
        }

        @Override
        Object lookUpInHost(Object key) {
            Object value = host.get(key);
            return value == null && !host.containsKey(key) ? NOTHING : value;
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
        int count() {
            return host.size();
        }

        @Override
        Object lookUpInHost(Object key) {
            return host.contains(key) ? Boolean.TRUE : NOTHING;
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
