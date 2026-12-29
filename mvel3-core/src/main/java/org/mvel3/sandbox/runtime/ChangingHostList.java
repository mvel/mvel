package org.mvel3.sandbox.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * A list of the host that a script may change. What is in it is still for reading.
 *
 * <p>Each method first runs all code of the script and converts what it puts in, then charges, and then changes the host's list by one call. So a limit or an exception of the script never leaves half of a change
 * in it. Elements that stay are not converted: they stay the same objects.
 *
 * <p>Code of the script can change the same list by way of the host, or in an evaluation inside this one. So before a change goes by position, the elements are compared with those that were seen.
 */
class ChangingHostList<E> extends HostList<E> {

    private final List<Object>        target;
    /** The view of the same list for reading, whose methods can be going through it just now. */
    private final HostList<?>         reading;
    /** For a part of a list: the list that it was taken from. */
    private final ChangingHostList<E> parent;
    private final int                 level;
    /** Whether {@code removeIf} and {@code replaceAll} of the host's list go through it once and from the start. That of {@code reversed()} goes backwards.
     * A part of a linked list tells all parts around it about each element that is removed.
     */
    private final boolean             isForwards;
    private       int                 changes;
    private       int                 puts;

    private static final Set<Class<?>> FORWARDS = Set.of(ArrayList.class, LinkedList.class, CopyOnWriteArrayList.class, Arrays.asList(1).getClass());

    ChangingHostList(Boundary boundary, List<Object> host, HostList<?> reading) {
        this(boundary, host, reading, null);
    }

    private ChangingHostList(Boundary boundary, List<Object> host, HostList<?> reading, ChangingHostList<E> parent) {
        super(boundary, host);
        this.target  = host;
        this.reading = reading;
        this.parent  = parent;
        this.level   = parent == null ? 1 : parent.level + 1;
        this.isForwards = parent == null ? FORWARDS.contains(host.getClass()) : parent.isForwards && hasIndex;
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

    /** By the size for changes of the host, by our own count for others. Never throws, as it is called after a change. */
    @Override
    final int changes() {
        return changes * 1_000_003 + target.size();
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
        Object raw  = raw(index);
        Object left = element == boundary.enter(raw) ? raw : leave(element);
        charge(index, 0);
        target.set(index, left);
        whole().puts++;
    }

    @Override
    final void splice(int from, int to, Object[] elements) {
        int size = count();
        if (!hasIndex && elements.length == 0 && to - from == 1) {
            removeAtCursor(from);
            return;
        }
        Object[] left = new Object[elements.length];
        for (int i = 0; i < left.length; i++) {left[i] = leave(elements[i]);}
        meter.object(3L * left.length); // a LinkedList makes an object for each
        charge(from, size - from + left.length);
        if (!hasIndex) {meter.steps((to - from) >> 4);}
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

    /** The cursor stays where it is, so that a loop that removes elements does not start again each time. */
    private void removeAtCursor(int index) {
        meter.steps(level);
        meter.checkTime();
        raw(index);
        ListIterator<?> at = cursor;
        at.remove();
        changed();
        cursor = at;
    }

    @Override
    final Object mark(int index) {
        return raw(index);
    }

    @Override
    final void checkMark(int index, Object mark) {
        if (index >= count() || !isSame(raw(index), mark)) {throw changedInLoop();}
    }

    @Override
    final int puts() {
        return whole().puts;
    }

    @Override
    public final boolean remove(Object object) {
        return removeFound(object, true);
    }

    /** An equals of the script can have moved the element that it found. */
    final boolean removeFound(Object object, boolean isFirst) {
        checkSplice();
        meter.step();
        int    size  = count();
        int    index = -1;
        Object found = null;
        lock();
        try {
            for (int i = 0; i < size && index < 0; i++) {
                int at = isFirst ? i : size - 1 - i;
                found = raw(at);
                if (values.equal(object, boundary.enter(found))) {index = at;}
            }
        } finally {
            unlock();
        }
        if (index < 0) {return false;}
        checkMark(index, found);
        splice(index, index + 1, NONE);
        return true;
    }

    /** Some lists make a new number for each call. */
    private static boolean isSame(Object left, Object right) {
        return left == right || left != null && right != null && Values.isPlain(left) && left.getClass() == right.getClass() && left.equals(right);
    }

    @Override
    final boolean keep(Predicate<E> isKept, ScriptCollection<?> asked) {
        meter.step();
        checkSplice();
        Object[] raw      = rawElements();
        Object[] elements = entered(raw);
        meter.object(raw.length >> 3);
        meter.object(raw.length);
        boolean[] marks = new boolean[raw.length];
        Object[]  kept  = new Object[raw.length];
        int       size  = 0;
        lock();
        asked.lock();
        try {
            for (int i = 0; i < marks.length; i++) {
                meter.step();
                marks[i] = !isKept.test(cast(elements[i]));
                if (!marks[i]) {kept[size++] = raw[i];}
            }
        } finally {
            asked.unlock();
            unlock();
        }
        if (size == raw.length) {return false;}
        checkBeforeChange(raw);
        if (isForwards) {
            int[] next = {0};
            target.removeIf(element -> marks[next[0]++]);
        } else {
            int length = size;
            orAsBefore(raw, () -> {
                putEach(raw, kept, length);
                target.subList(length, raw.length).clear();
            });
        }
        changed();
        return true;
    }

    /** The last that happens before a change which goes by position. */
    private void checkBeforeChange(Object[] seen) {
        meter.steps(seen.length >> 1);
        charge(0, 0);
        if (count() != seen.length) {throw changedInLoop();}
        for (int i = 0; i < seen.length; i++) {
            if (!isSame(raw(i), seen[i])) {throw changedInLoop();}
        }
        cursor = null;
    }

    /** Some lists of the JDK refuse an element, or to become shorter, when others are replaced already. */
    private void orAsBefore(Object[] old, Runnable change) {
        try {
            change.run();
        } catch (RuntimeException | Error e) {
            cursor = null;
            if (target.size() == old.length) {
                ListIterator<Object> all = hasIndex ? null : target.listIterator();
                for (int i = 0; i < old.length; i++) {
                    Object now = all == null ? target.get(i) : all.next();
                    if (now == old[i]) {continue;}
                    if (all == null) {
                        target.set(i, old[i]);
                    } else {
                        all.set(old[i]);
                    }
                }
            }
            throw e;
        }
    }

    /** Reads the clock if nobody knows how long it takes to replace an element: a CopyOnWriteArrayList can be behind it. {@link #orAsBefore} undoes all then. */
    private void putEach(Object[] old, Object[] elements, int length) {
        boolean isFast = Boundary.isFast(target);
        ListIterator<Object> all = hasIndex ? null : target.listIterator();
        for (int i = 0; i < length; i++) {
            if (all != null) {all.next();}
            if (elements[i] == old[i]) {continue;}
            if (!isFast) {meter.checkTime();}
            if (all != null) {
                all.set(elements[i]);
            } else {
                target.set(i, elements[i]);
            }
        }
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

    private void replaceBy(Object[] old, Object[] elements) {
        checkBeforeChange(old);
        if (isForwards) {
            int[] next = {0};
            orAsBefore(old, () -> target.replaceAll(element -> elements[next[0]++]));
        } else {
            orAsBefore(old, () -> putEach(old, elements, elements.length));
        }
        changed();
    }

    @Override
    public final void replaceAll(UnaryOperator<E> operator) {
        ScriptObjects.function(operator);
        meter.step();
        checkPut();
        Object[] raw      = rawElements();
        Object[] elements = entered(raw);
        meter.object(raw.length);
        Object[] replaced = new Object[raw.length];
        lock();
        try {
            for (int i = 0; i < raw.length; i++) {
                meter.step();
                Object result = operator.apply(cast(elements[i]));
                replaced[i] = result == elements[i] && !Boundary.holdsArray(result) ? raw[i] : leave(result);
            }
        } finally {
            unlock();
        }
        replaceBy(raw, replaced);
    }

    @Override
    public final void sort(Comparator<? super E> comparator) {
        if (comparator != null) {ScriptObjects.function(comparator);}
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
        replaceBy(raw, sorted);
    }

    @Override
    final void reverse() {
        checkPut();
        Object[] raw = rawElements();
        meter.object(raw.length);
        Object[] reversed = raw.clone();
        turnRound(reversed);
        checkBeforeChange(raw);
        orAsBefore(raw, () -> putEach(raw, reversed, reversed.length)); // ends no loop, as in Java
        whole().puts++;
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
        public Iterator<E> descendingIterator() {
            meter.step();
            meter.object(6);
            return new Backwards();
        }

        private final class Backwards extends ScriptIterator<E> {
            private int    next     = count();
            private int    last     = -1;
            private int    expected = changes();
            private Object mark;

            Backwards() {
                super(meter);
            }

            @Override
            public boolean hasNext() {
                return next > 0;
            }

            @Override
            public E next() {
                meter.step();
                checkChanges(expected);
                if (next <= 0) {throw new NoSuchElementException();}
                last = --next;
                mark = mark(last);
                return cast(at(last));
            }

            @Override
            public void remove() {
                meter.step();
                checkSplice();
                if (last < 0) {throw new IllegalStateException();}
                checkChanges(expected);
                checkMark(last, mark);
                splice(last, last + 1, NONE);
                last     = -1;
                expected = changes();
            }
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
            return removeFound(object, false);
        }
    }
}
