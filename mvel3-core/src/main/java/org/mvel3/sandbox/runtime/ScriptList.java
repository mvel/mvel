package org.mvel3.sandbox.runtime;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** All that lists have in common. What they differ in are {@link #at}, {@link #put}, {@link #store} and {@link #splice}. */
abstract class ScriptList<E> extends ScriptCollection<E> implements List<E>, RandomAccess {

    ScriptList(Values values) {
        super(values);
    }

    /** The element, neither charged nor checked. */
    abstract Object at(int index);

    /** Replaces one element. Neither charged nor checked. */
    abstract void put(int index, Object element);

    /** Replaces the elements from {@code from} to before {@code to} by others. Charges what is moved, before it changes anything. */
    abstract void splice(int from, int to, Object[] elements);

    /** Replaces some elements by as many others. Neither charged nor checked. */
    abstract void store(int from, Object[] elements);

    /** Replaces all elements by as many others. Neither charged nor checked. */
    void overwrite(Object[] elements) {
        store(0, elements);
    }

    /** Throws if an element cannot be replaced, or if the list is locked. */
    abstract void checkPut();

    /** Throws if no element can be added or removed, or if the list is locked. */
    abstract void checkSplice();

    /** {@code List.of} does not even let one ask for null. */
    boolean refusesNull() {
        return false;
    }

    /** What an iterator remembers of an element, so that it does not remove another one. Only the host can change a list without our noticing. */
    Object mark(int index) {
        return null;
    }

    void checkMark(int index, Object mark) {}

    /** How often an element was replaced by a script, after which a mark says nothing any more. */
    int puts() {
        return 0;
    }

    /** Copies as many elements as the target can take. */
    abstract void copyTo(int from, Object[] target);

    @Override
    Object[] elements() {
        int size = count();
        meter.object(size);
        meter.bulk(size);
        Object[] result = new Object[size];
        copyTo(0, result);
        return result;
    }

    @SuppressWarnings("unchecked")
    final E cast(Object element) {
        return (E) element;
    }

    @Override
    public E get(int index) {
        meter.step();
        return cast(at(Objects.checkIndex(index, count())));
    }

    @Override
    public E set(int index, E element) {
        meter.step();
        checkPut();
        Object old = at(Objects.checkIndex(index, count()));
        put(index, element);
        return cast(old);
    }

    @Override
    public boolean add(E element) {
        meter.step();
        checkSplice();
        splice(count(), count(), new Object[] {element});
        return true;
    }

    @Override
    public void add(int index, E element) {
        meter.step();
        checkSplice();
        checkPosition(index);
        splice(index, index, new Object[] {element});
    }

    private void checkPosition(int index) {
        if (index < 0 || index > count()) {throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + count());}
    }

    @Override
    public boolean addAll(Collection<? extends E> c) {
        meter.step();
        checkSplice();
        return insert(count(), c);
    }

    @Override
    public boolean addAll(int index, Collection<? extends E> c) {
        meter.step();
        checkSplice();
        checkPosition(index);
        return insert(index, c);
    }

    private boolean insert(int index, Collection<? extends E> c) {
        Object[] elements = known(c).elements();
        if (elements.length == 0) {return false;}
        splice(index, index, elements);
        return true;
    }

    @Override
    public E remove(int index) {
        meter.step();
        checkSplice();
        Object old = at(Objects.checkIndex(index, count()));
        splice(index, index + 1, NONE);
        return cast(old);
    }

    static final Object[] NONE = {};

    @Override
    public boolean remove(Object object) {
        checkSplice();
        int index = indexOf(object);
        if (index < 0) {return false;}
        splice(index, index + 1, NONE);
        return true;
    }

    @Override
    public void clear() {
        meter.step();
        checkSplice();
        splice(0, count(), NONE);
    }

    @Override
    public boolean contains(Object object) {
        return indexOf(object) >= 0;
    }

    @Override
    public int indexOf(Object object) {
        return find(object, 0, count(), 1);
    }

    @Override
    public int lastIndexOf(Object object) {
        return find(object, count() - 1, -1, -1);
    }

    private int find(Object object, int from, int end, int by) {
        if (refusesNull()) {Objects.requireNonNull(object);}
        meter.step();
        lock();
        try {
            for (int i = from; i != end; i += by) {
                if (values.equal(object, at(i))) {return i;}
            }
            return -1;
        } finally {
            unlock();
        }
    }

    @Override
    public boolean removeIf(Predicate<? super E> filter) {
        ScriptObjects.function(filter);
        return keep(element -> !filter.test(element), this);
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        return keepBy(known(c), false);
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        return keepBy(known(c), true);
    }

    private boolean keepBy(ScriptCollection<?> other, boolean isKept) {
        return keep(element -> other.contains(element) == isKept, other);
    }

    /** @param asked is locked as well while the elements are looked at; it can be this list */
    boolean keep(Predicate<E> isKept, ScriptCollection<?> asked) {
        meter.step();
        checkSplice();
        Object[] kept = elements();
        int      size = 0;
        lock();
        asked.lock();
        try {
            for (Object element : kept) {
                meter.step();
                if (isKept.test(cast(element))) {kept[size++] = element;}
            }
        } finally {
            asked.unlock();
            unlock();
        }
        if (size == kept.length) {return false;}
        meter.object(size);
        splice(0, count(), Arrays.copyOf(kept, size));
        return true;
    }

    @Override
    public void replaceAll(UnaryOperator<E> operator) {
        ScriptObjects.function(operator);
        meter.step();
        checkPut();
        Object[] elements = elements();
        lock();
        try {
            for (int i = 0; i < elements.length; i++) {
                meter.step();
                elements[i] = operator.apply(cast(elements[i]));
            }
        } finally {
            unlock();
        }
        meter.bulk(elements.length);
        overwrite(elements);
    }

    /** @param comparator null for the natural order */
    @Override
    public void sort(Comparator<? super E> comparator) {
        if (comparator != null) {ScriptObjects.function(comparator);}
        meter.step();
        checkPut();
        Object[] elements = elements();
        lock();
        try {
            sort(values, elements, comparator);
        } finally {
            unlock();
        }
        meter.bulk(elements.length);
        overwrite(elements);
    }

    /**
     * @param elements   a copy that nothing else can change meanwhile
     * @param comparator null for the natural order
     */
    static void sort(Values values, Object[] elements, Comparator<?> comparator) {
        values.meter.object(elements.length / 2); // what sorting needs at most
        values.meter.steps(elements.length);
        Comparator<Object> known = ScriptMap.cast(comparator);
        Arrays.sort(elements, (l, r) -> {
            if (known == null) {return values.compare(l, r);}
            values.meter.step();
            return known.compare(l, r);
        });
    }

    /** For {@code Collections.reverse}. */
    void reverse() {
        checkPut();
        Object[] elements = elements();
        turnRound(elements);
        meter.bulk(elements.length);
        store(0, elements); // ends no loop, as in Java
    }

    static void turnRound(Object[] elements) {
        for (int i = 0, j = elements.length - 1; i < j; i++, j--) {
            Object element = elements[i];
            elements[i] = elements[j];
            elements[j] = element;
        }
    }

    @Override
    public List<E> subList(int from, int to) {
        meter.step();
        if (from < 0) {throw new IndexOutOfBoundsException("fromIndex = " + from);}
        if (to > count()) {throw new IndexOutOfBoundsException("toIndex = " + to);}
        if (from > to) {throw new IllegalArgumentException("fromIndex(" + from + ") > toIndex(" + to + ")");}
        meter.object(8);
        return part(from, to);
    }

    abstract List<E> part(int from, int to);

    @Override
    public Iterator<E> iterator() {
        meter.step();
        meter.object(5);
        return new Items();
    }

    private final class Items extends ScriptIterator<E> {
        private int next;
        private int last     = -1;
        private int expected = changes();
        private Object mark;
        private int    puts;

        Items() {
            super(meter);
        }

        @Override
        public boolean hasNext() {
            return next != count();
        }

        @Override
        public E next() {
            meter.step();
            checkChanges(expected);
            if (next >= count()) {throw new NoSuchElementException();}
            last = next++;
            mark = mark(last);
            puts = puts();
            return cast(at(last));
        }

        @Override
        public void remove() {
            meter.step();
            checkSplice();
            if (last < 0) {throw new IllegalStateException();}
            checkChanges(expected);
            if (puts() == puts) {checkMark(last, mark);}
            splice(last, last + 1, NONE);
            next     = last;
            last     = -1;
            expected = changes();
        }
    }

    @Override
    public boolean equalTo(Object object) {
        if (!(object instanceof ScriptList<?> other) || other.count() != count()) {return false;}
        lock();
        other.lock();
        try {
            for (int i = 0; i < count(); i++) {
                if (!values.equal(at(i), other.at(i))) {return false;}
            }
            return true;
        } finally {
            other.unlock();
            unlock();
        }
    }

    @Override
    public int hash() {
        lock();
        try {
            int result = 1;
            for (int i = 0; i < count(); i++) {result = 31 * result + values.hash(at(i));}
            return result;
        } finally {
            unlock();
        }
    }

    @Override
    public ListIterator<E> listIterator() {
        throw notAvailable();
    }

    @Override
    public ListIterator<E> listIterator(int index) {
        throw notAvailable();
    }
}
