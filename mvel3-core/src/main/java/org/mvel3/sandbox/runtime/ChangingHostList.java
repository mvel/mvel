package org.mvel3.sandbox.runtime;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * A list of the host that a script may change. What is in it is still for reading.
 *
 * <p>Each method first runs all code of the script and converts what it puts in, then charges, and then changes the host's list by one call. So a limit or an exception of the script never leaves half of a change
 * in it. Elements that stay are not converted: they stay the same objects.
 */
class ChangingHostList<E> extends HostList<E> {

    private final List<Object>        target;
    /** The view of the same list for reading, whose methods can be going through it just now. */
    private final HostList<?>         reading;
    /** For a part of a list: the list that it was taken from. */
    private final ChangingHostList<E> parent;
    private final int                 level;
    private       int                 changes;

    ChangingHostList(Boundary boundary, List<Object> host, HostList<?> reading) {
        this(boundary, host, reading, null);
    }

    private ChangingHostList(Boundary boundary, List<Object> host, HostList<?> reading, ChangingHostList<E> parent) {
        super(boundary, host);
        this.target  = host;
        this.reading = reading;
        this.parent  = parent;
        this.level   = parent == null ? 1 : parent.level + 1;
    }

    @Override
    public final boolean isForChanging() {
        return true;
    }

    @Override
    public final boolean isPart() {
        return parent != null;
    }

    private ChangingHostList<E> whole() {
        ChangingHostList<E> whole = this;
        while (whole.parent != null) {whole = whole.parent;}
        return whole;
    }

    @Override
    final void lock() {
        meter.steps(level >> 6);
        whole().locks++;
    }

    @Override
    final void unlock() {
        whole().locks--;
    }

    @Override
    final void checkPut() {
        meter.steps(level >> 6);
        if (whole().locks > 0 || reading.locks > 0) {throw inUse();}
    }

    @Override
    final void checkSplice() {
        checkPut();
    }

    /** By the size for changes of the host, by our own count for others. */
    @Override
    final int changes() {
        return changes * 1_000_003 + count();
    }

    private void changed() {
        for (ChangingHostList<E> list = this; list != null; list = list.parent) {
            list.changes++;
            list.cursor = null;
        }
        reading.cursor = null;
    }

    private Object leave(Object element) {
        return boundary.store(element, Object.class);
    }

    private void charge(int from, int moved) {
        meter.steps(level);
        meter.bulk(moved);
        meter.steps(walk(from));
        meter.checkTime();
    }

    @Override
    final void put(int index, Object element) {
        Object left = leave(element);
        charge(index, 0);
        target.set(index, left);
    }

    @Override
    final void splice(int from, int to, Object[] elements) {
        int      size = count();
        Object[] left = new Object[elements.length];
        for (int i = 0; i < left.length; i++) {left[i] = leave(elements[i]);}
        meter.object(2L * left.length);
        charge(from, size - from + left.length);
        if (count() != size) {throw changedInLoop();}
        if (from == 0 && to == size && left.length == 0) {
            target.clear();
        } else if (to - from == 1) {
            target.remove(from);
        } else if (to > from) {
            target.subList(from, to).clear();
        }
        if (left.length == 1) {
            if (from == size) {
                target.add(left[0]);
            } else {
                target.add(from, left[0]);
            }
        } else if (left.length > 1) {
            target.addAll(from, Arrays.asList(left));
        }
        changed();
    }

    @Override
    final boolean keep(Predicate<E> isKept, ScriptCollection<?> asked) {
        meter.step();
        checkSplice();
        Object[] elements = elements();
        meter.object(elements.length >> 3);
        boolean[] marks = new boolean[elements.length];
        int       found = 0;
        lock();
        asked.lock();
        try {
            for (int i = 0; i < marks.length; i++) {
                meter.step();
                marks[i] = !isKept.test(cast(elements[i]));
                if (marks[i]) {found++;}
            }
        } finally {
            asked.unlock();
            unlock();
        }
        if (found == 0) {return false;}
        meter.steps(marks.length >> 2);
        charge(0, 0);
        checkSize(marks.length);
        int[] next = {0};
        target.removeIf(element -> marks[next[0]++]);
        changed();
        return true;
    }

    /** Code of the script can have called a member of the host that changed the list. */
    private void checkSize(int expected) {
        if (count() != expected) {throw changedInLoop();}
    }

    private Object[] rawElements() {
        int size = count();
        meter.object(size);
        meter.steps(size >> 2);
        Object[] result = new Object[size];
        for (int i = 0; i < size; i++) {result[i] = raw(i);}
        return result;
    }

    private Object[] entered(Object[] raw) {
        meter.object(raw.length);
        meter.steps(raw.length);
        Object[] result = new Object[raw.length];
        for (int i = 0; i < raw.length; i++) {result[i] = boundary.enter(raw[i]);}
        return result;
    }

    private void replaceBy(Object[] raw) {
        meter.steps(raw.length >> 2);
        charge(0, 0);
        checkSize(raw.length);
        int[] next = {0};
        target.replaceAll(old -> raw[next[0]++]);
        changed();
    }

    @Override
    public final void replaceAll(UnaryOperator<E> operator) {
        Objects.requireNonNull(operator);
        meter.step();
        checkPut();
        Object[] raw      = rawElements();
        Object[] elements = entered(raw);
        lock();
        try {
            for (int i = 0; i < raw.length; i++) {
                meter.step();
                Object replaced = operator.apply(cast(elements[i]));
                if (replaced != elements[i]) {raw[i] = leave(replaced);}
            }
        } finally {
            unlock();
        }
        replaceBy(raw);
    }

    @Override
    public final void sort(Comparator<? super E> comparator) {
        meter.step();
        checkPut();
        Object[]  raw      = rawElements();
        Object[]  elements = entered(raw);
        meter.object(4L * raw.length); // the order, and what sorting needs
        Integer[] order = new Integer[raw.length];
        for (int i = 0; i < order.length; i++) {order[i] = i;}
        lock();
        try {
            Arrays.sort(order, comparatorOf(comparator, elements));
        } finally {
            unlock();
        }
        Object[] sorted = new Object[raw.length];
        for (int i = 0; i < sorted.length; i++) {sorted[i] = raw[order[i]];}
        replaceBy(sorted);
    }

    private Comparator<Integer> comparatorOf(Comparator<? super E> comparator, Object[] elements) {
        return (l, r) -> {
            if (comparator == null) {return values.compare(elements[l], elements[r]);}
            meter.step();
            return comparator.compare(cast(elements[l]), cast(elements[r]));
        };
    }

    @Override
    final List<E> part(int from, int to) {
        meter.steps(level >> 6);
        return new ChangingHostList<>(boundary, target.subList(from, to), reading, this);
    }

    /** For {@code LinkedList}, which is a deque as well. */
    static final class Linked<E> extends ChangingHostList<E> implements HostEnds<E> {

        Linked(Boundary boundary, List<Object> host, HostList<?> reading) {
            super(boundary, host, reading);
        }

        @Override
        public Boundary boundary() {
            return boundary;
        }

        @Override
        public E getFirst() {
            return HostEnds.super.getFirst();
        }

        @Override
        public E getLast() {
            return HostEnds.super.getLast();
        }

        @Override
        public void addFirst(E element) {
            add(0, element);
        }

        @Override
        public void addLast(E element) {
            add(element);
        }

        @Override
        public boolean offerFirst(E element) {
            add(0, element);
            return true;
        }

        @Override
        public boolean offerLast(E element) {
            return add(element);
        }

        @Override
        public boolean offer(E element) {
            return add(element);
        }

        @Override
        public void push(E element) {
            add(0, element);
        }

        @Override
        public E pollFirst() {
            return isEmpty() ? null : remove(0);
        }

        @Override
        public E pollLast() {
            return isEmpty() ? null : remove(count() - 1);
        }

        @Override
        public E poll() {
            return pollFirst();
        }

        @Override
        public E removeFirst() {
            if (isEmpty()) {throw new NoSuchElementException();}
            return remove(0);
        }

        @Override
        public E removeLast() {
            if (isEmpty()) {throw new NoSuchElementException();}
            return remove(count() - 1);
        }

        @Override
        public E remove() {
            return removeFirst();
        }

        @Override
        public E pop() {
            return removeFirst();
        }

        @Override
        public boolean removeFirstOccurrence(Object object) {
            return remove(object);
        }

        @Override
        public boolean removeLastOccurrence(Object object) {
            checkSplice();
            int index = lastIndexOf(object);
            if (index < 0) {return false;}
            remove(index);
            return true;
        }
    }
}
