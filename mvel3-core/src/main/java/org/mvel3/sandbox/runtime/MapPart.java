package org.mvel3.sandbox.runtime;

import org.mvel3.sandbox.runtime.ScriptMap.Node;

import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/** The keys, values or entries of a map, as a view of it. Sets are the keys of a map of their own. */
abstract class MapPart<E> extends ScriptCollection<E> {

    final ScriptMap<Object, Object> map;

    MapPart(ScriptMap<?, ?> map) {
        super(map.values);
        this.map = ScriptMap.cast(map);
        meter.object(3);
    }

    abstract Object part(Node<Object, Object> node);

    /** The first entry with this part, or null. The map is locked meanwhile. Sets {@link ScriptMap#lastPlace}. */
    abstract Node<Object, Object> findPart(Object part);

    boolean hasPart(Object part) {
        return findPart(part) != null;
    }

    @Override
    final int count() {
        return map.count();
    }

    @Override
    final int changes() {
        return map.changes();
    }

    @Override
    final void lock() {
        map.locks++;
    }

    @Override
    final void unlock() {
        map.locks--;
    }

    @Override
    final Object[] elements() {
        int size = count();
        meter.object(size);
        meter.steps(size >> 2);
        Object[] result = new Object[size];
        int      i      = 0;
        for (Iterator<Node<Object, Object>> all = map.nodes(); all.hasNext(); ) {
            if (i == size) {throw changedInLoop();}
            result[i++] = part(all.next());
        }
        if (i != size) {throw changedInLoop();} // can happen in a map of the host that another thread changes
        return result;
    }

    @Override
    public final boolean contains(Object object) {
        if (map.refusesNull()) {Objects.requireNonNull(object);}
        meter.step();
        return map.locked(() -> hasPart(object));
    }

    private Node<Object, Object> find(Object object) {
        if (map.refusesNull()) {Objects.requireNonNull(object);}
        meter.step();
        lock();
        try {
            return findPart(object);
        } finally {
            unlock();
        }
    }

    @Override
    public boolean add(E element) {
        throw new UnsupportedOperationException("Nothing can be added to a part of a map");
    }

    @Override
    public boolean addAll(Collection<? extends E> c) {
        meter.step();
        map.checkChange();
        boolean isChanged = false;
        for (Object element : known(c).elements()) {isChanged |= add(ScriptMap.cast(element));}
        return isChanged;
    }

    @Override
    public final boolean remove(Object object) {
        map.checkChange();
        Node<Object, Object> node = find(object);
        if (node == null) {return false;}
        map.delete(node, map.lastPlace);
        return true;
    }

    @Override
    public final void clear() {
        map.clear();
    }

    @Override
    public final boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        return removeWhere(filter, this);
    }

    @Override
    public final boolean removeAll(Collection<?> c) {
        ScriptCollection<?> other = known(c);
        if (!(this instanceof Set) || map instanceof HostTable || other.count() >= count()) {return removeWhere(other::contains, other);}
        meter.step();
        map.checkChange();
        boolean isChanged = false;
        for (Object element : other.elements()) {isChanged |= remove(element);}
        return isChanged;
    }

    @Override
    public final boolean retainAll(Collection<?> c) {
        ScriptCollection<?> other = known(c);
        return removeWhere(element -> !other.contains(element), other);
    }

    /** @param asked is locked as well while the elements are looked at; it can be this collection */
    private boolean removeWhere(Predicate<? super E> filter, ScriptCollection<?> asked) {
        meter.step();
        map.checkChange();
        meter.object(count() >> 3);
        boolean[] marks = new boolean[count()];
        Object[]  nodes = null;
        if (map instanceof HostTable) {
            meter.object(marks.length);
            nodes = new Object[marks.length];
        }
        int       i     = 0;
        int       found = 0;
        lock();
        asked.lock();
        try {
            for (Iterator<Node<Object, Object>> all = map.nodes(); all.hasNext(); i++) {
                meter.step();
                Node<Object, Object> node = all.next();
                if (i == marks.length) {throw changedInLoop();}
                if (nodes != null) {nodes[i] = node;}
                if (filter.test(ScriptMap.cast(part(node)))) {
                    marks[i] = true;
                    found++;
                }
            }
        } finally {
            asked.unlock();
            unlock();
        }
        if (found == 0) {return false;}
        map.deleteMarked(marks, nodes);
        return true;
    }

    @Override
    public final Iterator<E> iterator() {
        meter.step();
        meter.object(6);
        return new Parts();
    }

    private final class Parts extends ScriptIterator<E> {
        private final Iterator<Node<Object, Object>> nodes    = map.nodes();
        private       int                            expected = map.changes();
        private       boolean                        canRemove;

        Parts() {
            super(meter);
        }

        @Override
        public boolean hasNext() {
            return nodes.hasNext();
        }

        @Override
        public E next() {
            meter.step();
            checkChanges(expected);
            E next = ScriptMap.cast(part(nodes.next()));
            canRemove = true;
            return next;
        }

        @Override
        public void remove() {
            meter.step();
            map.checkChange();
            if (!canRemove) {throw new IllegalStateException();}
            checkChanges(expected);
            nodes.remove();
            canRemove = false;
            expected  = map.changes();
        }
    }

    /** For sets, as in Java: as many elements, and all of them in the other one too. */
    @Override
    public boolean equalTo(Object object) {
        if (!(this instanceof Set) || !(object instanceof Set) || !(object instanceof ScriptCollection<?> other) || other.count() != count()) {return false;}
        try {
            return containsAll(other);
        } catch (ClassCastException | NullPointerException e) {
            return false;
        }
    }

    @Override
    public int hash() {
        if (!(this instanceof Set)) {return values.number(this);}
        lock();
        try {
            int result = 0;
            for (Iterator<Node<Object, Object>> all = map.nodes(); all.hasNext(); ) {result += values.hash(part(all.next()));}
            return result;
        } finally {
            unlock();
        }
    }

    static final class OfValues<V> extends MapPart<V> {

        OfValues(ScriptMap<?, V> map) {
            super(map);
        }

        @Override
        Object part(Node<Object, Object> node) {
            return node.value;
        }

        @Override
        Node<Object, Object> findPart(Object value) {
            for (Iterator<Node<Object, Object>> all = map.nodes(); all.hasNext(); ) {
                Node<Object, Object> node = all.next();
                if (values.equal(value, node.value)) {
                    map.lastPlace = ScriptMap.UNKNOWN;
                    return node;
                }
            }
            return null;
        }
    }

    static final class OfEntries<K, V> extends MapPart<Map.Entry<K, V>> implements Set<Map.Entry<K, V>> {

        OfEntries(ScriptMap<K, V> map) {
            super(map);
        }

        @Override
        Object part(Node<Object, Object> node) {
            return node;
        }

        @Override
        Node<Object, Object> findPart(Object entry) {
            if (!(entry instanceof ScriptEntry<?, ?> searched)) {return null;}
            if (map instanceof HostTable && !map.has(searched.key)) {return null;}
            Node<Object, Object> node  = map.find(searched.key);
            long                 place = map.lastPlace;
            if (node == null || !values.equal(node.value, searched.value())) {return null;}
            map.lastPlace = place;
            return node;
        }
    }
}
