package org.mvel3.sandbox.runtime;

import java.util.AbstractCollection;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.AbstractSequentialList;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Optional;
import java.util.RandomAccess;
import java.util.Set;

/**
 * What a member of the host gets as argument if a script passes a collection that came in for reading: a view that cannot be changed, and neither can the collections in it. Those of {@link java.util.Collections}
 * hand out what is inside as it is, so the member could put that somewhere that the script may change.
 *
 * <p>The host can keep such a view after the evaluation, so there is nothing of the script or its meter in it.
 */
final class ReadOnly {

    private ReadOnly() {}

    /** Marks the views, so that none is put around another. */
    private interface View {}

    static Object of(Object object) {
        if (Values.isPlain(object) || object instanceof View) {return object;}
        if (object instanceof List<?> list) {return list instanceof RandomAccess ? new Indexed(list) : new Linked(list);}
        if (object instanceof Set<?> set) {return new OfSet(set);}
        if (object instanceof Collection<?> collection) {return new OfCollection(collection);}
        if (object instanceof Map<?, ?> map) {return new OfMap(map);}
        if (object instanceof Map.Entry<?, ?> entry) {return new AbstractMap.SimpleImmutableEntry<>(of(entry.getKey()), of(entry.getValue()));}
        if (object instanceof Optional<?> optional) {return optional.map(ReadOnly::of);}
        return object instanceof Object[] array ? copy(array) : object;
    }

    /** A script gets a copy of each array, so only what is in it matters. */
    private static Object[] copy(Object[] array) {
        Object[] copy = null;
        for (int i = 0; i < array.length; i++) {
            Object element = of(array[i]);
            if (element == array[i]) {continue;}
            if (!array.getClass().getComponentType().isInstance(element)) {throw new UnsupportedOperationException("An array of " + array.getClass().getComponentType().getName() + " has no view for reading");}
            if (copy == null) {copy = array.clone();}
            copy[i] = element;
        }
        return copy == null ? array : copy;
    }

    private record Items(Iterator<?> host) implements Iterator<Object> {
        @Override
        public boolean hasNext() {
            return host.hasNext();
        }

        @Override
        public Object next() {
            return of(host.next());
        }
    }

    private static final class Indexed extends AbstractList<Object> implements RandomAccess, View {
        private final List<?> host;

        Indexed(List<?> host) {
            this.host = host;
        }

        @Override
        public Object get(int index) {
            return of(host.get(index));
        }

        @Override
        public int size() {
            return host.size();
        }
    }

    private static final class Linked extends AbstractSequentialList<Object> implements View {
        private final List<?> host;

        Linked(List<?> host) {
            this.host = host;
        }

        @Override
        public int size() {
            return host.size();
        }

        @Override
        public ListIterator<Object> listIterator(int index) {
            ListIterator<?> all = host.listIterator(index);
            return new ListIterator<>() {
                @Override
                public boolean hasNext() {
                    return all.hasNext();
                }

                @Override
                public Object next() {
                    return of(all.next());
                }

                @Override
                public boolean hasPrevious() {
                    return all.hasPrevious();
                }

                @Override
                public Object previous() {
                    return of(all.previous());
                }

                @Override
                public int nextIndex() {
                    return all.nextIndex();
                }

                @Override
                public int previousIndex() {
                    return all.previousIndex();
                }

                @Override
                public void remove() {
                    throw new UnsupportedOperationException();
                }

                @Override
                public void set(Object element) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public void add(Object element) {
                    throw new UnsupportedOperationException();
                }
            };
        }
    }

    private static final class OfCollection extends AbstractCollection<Object> implements View {
        private final Collection<?> host;

        OfCollection(Collection<?> host) {
            this.host = host;
        }

        @Override
        public Iterator<Object> iterator() {
            return new Items(host.iterator());
        }

        @Override
        public int size() {
            return host.size();
        }

        @Override
        public void clear() {
            throw new UnsupportedOperationException();
        }

        /** Such a collection is compared by identity, but there can be many views of it. */
        @Override
        public boolean equals(Object object) {
            return object instanceof OfCollection other && other.host == host;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(host);
        }
    }

    private static final class OfSet extends AbstractSet<Object> implements View {
        private final Set<?> host;

        OfSet(Set<?> host) {
            this.host = host;
        }

        @Override
        public Iterator<Object> iterator() {
            return new Items(host.iterator());
        }

        @Override
        public int size() {
            return host.size();
        }

        @Override
        public boolean contains(Object object) {
            return host.contains(object);
        }

        @Override
        public void clear() {
            throw new UnsupportedOperationException();
        }
    }

    private static final class OfMap extends AbstractMap<Object, Object> implements View {
        private final Map<?, ?> host;

        OfMap(Map<?, ?> host) {
            this.host = host;
        }

        @Override
        public Object get(Object key) {
            return of(host.get(key));
        }

        @Override
        public boolean containsKey(Object key) {
            return host.containsKey(key);
        }

        @Override
        public int size() {
            return host.size();
        }

        @Override
        public void clear() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Object remove(Object key) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Set<Entry<Object, Object>> entrySet() {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Set<Entry<Object, Object>> entries = (Set) new OfSet(host.entrySet());
            return entries;
        }
    }
}
