package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.Deque;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Predicate;

/** What a script gets for {@link java.util.ArrayDeque}. As there, null is refused, and equals and hashCode are by identity. A capacity that a script gives is not needed. */
final class ScriptDeque<E> extends ScriptCollection<E> implements Deque<E> {

    private static final int FIRST_CAPACITY = 16;

    /** The first element is at {@link #head}; after the end it goes on at the start. */
    private Object[] data;
    private int      head;
    private int      size;
    private int      changes;
    private int      locks;

    ScriptDeque(Values values) {
        super(values);
        meter.object(5L + FIRST_CAPACITY);
        data = new Object[FIRST_CAPACITY];
    }

    @Override
    int count() {
        return size;
    }

    @Override
    int changes() {
        return changes;
    }

    @Override
    void lock() {
        locks++;
    }

    @Override
    void unlock() {
        locks--;
    }

    private void checkChange() {
        if (locks > 0) {throw inUse();}
    }

    private int slot(int index) {
        int slot = head + index;
        return slot >= data.length ? slot - data.length : slot;
    }

    @SuppressWarnings("unchecked")
    private E at(int index) {
        return (E) data[slot(index)];
    }

    @Override
    Object[] elements() {
        meter.object(size);
        meter.bulk(size);
        return copy(size);
    }

    private Object[] copy(int length) {
        Object[] result    = new Object[length];
        int      untilEnd  = Math.min(size, data.length - head);
        System.arraycopy(data, head, result, 0, untilEnd);
        System.arraycopy(data, 0, result, untilEnd, size - untilEnd);
        return result;
    }

    private void insert(Object element, boolean isFirst) {
        meter.step();
        Objects.requireNonNull(element);
        checkChange();
        if (size == data.length) {
            int capacity = size * 2;
            meter.object(capacity);
            meter.bulk(size);
            data = copy(capacity);
            head = 0;
        }
        if (isFirst) {
            head = head == 0 ? data.length - 1 : head - 1;
            data[head] = element;
        } else {
            data[slot(size)] = element;
        }
        size++;
        changes++;
    }

    /** The first or last element, or null if there is none. */
    private E poll(boolean isFirst) {
        meter.step();
        checkChange();
        if (size == 0) {return null;}
        int slot = slot(isFirst ? 0 : size - 1);
        @SuppressWarnings("unchecked")
        E element = (E) data[slot];
        data[slot] = null;
        if (isFirst) {head = slot(1);}
        size--;
        changes++;
        return element;
    }

    private void delete(int index) {
        meter.bulk(size);
        int slot = slot(index);
        int last = slot(size - 1);
        if (last < slot) { // the rest goes over the end of the array
            System.arraycopy(data, slot + 1, data, slot, data.length - 1 - slot);
            data[data.length - 1] = data[0];
            slot = 0;
        }
        System.arraycopy(data, slot + 1, data, slot, last - slot);
        data[slot(size - 1)] = null;
        size--;
        changes++;
    }

    private static <T> T orThrow(T element) {
        if (element == null) {throw new NoSuchElementException();}
        return element;
    }

    @Override
    public void addFirst(E element) {
        insert(element, true);
    }

    @Override
    public void addLast(E element) {
        insert(element, false);
    }

    @Override
    public boolean offerFirst(E element) {
        insert(element, true);
        return true;
    }

    @Override
    public boolean offerLast(E element) {
        insert(element, false);
        return true;
    }

    @Override
    public boolean add(E element) {
        insert(element, false);
        return true;
    }

    @Override
    public boolean offer(E element) {
        insert(element, false);
        return true;
    }

    @Override
    public void push(E element) {
        insert(element, true);
    }

    @Override
    public E pollFirst() {
        return poll(true);
    }

    @Override
    public E pollLast() {
        return poll(false);
    }

    @Override
    public E poll() {
        return poll(true);
    }

    @Override
    public E removeFirst() {
        return orThrow(poll(true));
    }

    @Override
    public E removeLast() {
        return orThrow(poll(false));
    }

    @Override
    public E remove() {
        return orThrow(poll(true));
    }

    @Override
    public E pop() {
        return orThrow(poll(true));
    }

    @Override
    public E peekFirst() {
        meter.step();
        return size == 0 ? null : at(0);
    }

    @Override
    public E peekLast() {
        meter.step();
        return size == 0 ? null : at(size - 1);
    }

    @Override
    public E peek() {
        return peekFirst();
    }

    @Override
    public E getFirst() {
        return orThrow(peekFirst());
    }

    @Override
    public E getLast() {
        return orThrow(peekLast());
    }

    @Override
    public E element() {
        return orThrow(peekFirst());
    }

    /** Or -1. */
    private int indexOf(Object object, boolean isFirst) {
        meter.step();
        if (object == null) {return -1;}
        lock();
        try {
            for (int i = 0; i < size; i++) {
                int index = isFirst ? i : size - 1 - i;
                if (values.equal(object, at(index))) {return index;}
            }
            return -1;
        } finally {
            unlock();
        }
    }

    private boolean remove(Object object, boolean isFirst) {
        checkChange();
        int index = indexOf(object, isFirst);
        if (index < 0) {return false;}
        delete(index);
        return true;
    }

    @Override
    public boolean contains(Object object) {
        return indexOf(object, true) >= 0;
    }

    @Override
    public boolean remove(Object object) {
        return remove(object, true);
    }

    @Override
    public boolean removeFirstOccurrence(Object object) {
        return remove(object, true);
    }

    @Override
    public boolean removeLastOccurrence(Object object) {
        return remove(object, false);
    }

    @Override
    public boolean addAll(Collection<? extends E> c) {
        meter.step();
        checkChange();
        Object[] added = known(c).elements();
        for (Object element : added) {insert(element, false);}
        return added.length > 0;
    }

    @Override
    public boolean removeIf(Predicate<? super E> filter) {
        ScriptObjects.function(filter);
        return keep(element -> !filter.test(element), this);
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        ScriptCollection<?> other = known(c);
        return keep(element -> !other.contains(element), other);
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        ScriptCollection<?> other = known(c);
        return keep(other::contains, other);
    }

    /** @param asked is locked as well while the elements are looked at; it can be this deque */
    private boolean keep(Predicate<E> isKept, ScriptCollection<?> asked) {
        meter.step();
        checkChange();
        meter.object(data.length);
        meter.bulk(data.length);
        Object[] kept  = new Object[data.length];
        int      count = 0;
        lock();
        asked.lock();
        try {
            for (int i = 0; i < size; i++) {
                meter.step();
                E element = at(i);
                if (isKept.test(element)) {kept[count++] = element;}
            }
        } finally {
            asked.unlock();
            unlock();
        }
        if (count == size) {return false;}
        data = kept;
        head = 0;
        size = count;
        changes++;
        return true;
    }

    @Override
    public void clear() {
        meter.step();
        checkChange();
        meter.object(FIRST_CAPACITY);
        data = new Object[FIRST_CAPACITY];
        head = 0;
        size = 0;
        changes++;
    }

    @Override
    public Iterator<E> iterator() {
        return new Items(true);
    }

    @Override
    public Iterator<E> descendingIterator() {
        return new Items(false);
    }

    private final class Items extends ScriptIterator<E> {
        private final boolean isForward;
        private       int     expected = changes;
        private       int     next;
        private       int     current  = -1;

        Items(boolean isForward) {
            super(meter);
            meter.step();
            meter.object(5);
            this.isForward = isForward;
            this.next      = isForward ? 0 : size - 1;
        }

        @Override
        public boolean hasNext() {
            return isForward ? next < size : next >= 0;
        }

        @Override
        public E next() {
            meter.step();
            checkChanges(expected);
            if (!hasNext()) {throw new NoSuchElementException();}
            current = next;
            next += isForward ? 1 : -1;
            return at(current);
        }

        @Override
        public void remove() {
            meter.step();
            checkChange();
            if (current < 0) {throw new IllegalStateException();}
            checkChanges(expected);
            delete(current);
            if (isForward) {next--;}
            current  = -1;
            expected = changes;
        }
    }

    @Override
    public boolean equalTo(Object object) {
        return false; // the same object was found to be equal already
    }

    @Override
    public int hash() {
        return values.number(this);
    }
}
