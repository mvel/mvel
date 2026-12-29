package org.mvel3.sandbox.runtime;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

/**
 * What is called for the constructors and static methods that a script can use of the collections of the JDK. Those of {@link Comparator} are in {@link ScriptComparators}.
 *
 * <p>The names are {@code newArrayList} for {@code new ArrayList}, {@code listOf} for {@code List.of} and so on; those of {@code Collections} and {@code Arrays} are the same as there. All forms of {@code of} take
 * an array here. It is copied, as it can be one that the script made.
 */
public final class ScriptCollections {

    private ScriptCollections() {}

    // Constructors. A capacity is only a hint.

    public static <E> List<E> newArrayList(Values values) {
        values.meter.step();
        return new ScriptArrayList<>(values);
    }

    public static <E> List<E> newArrayList(Values values, int capacity) {
        values.meter.step();
        return new ScriptArrayList<>(values, capacity);
    }

    public static <E> List<E> newArrayList(Values values, Collection<? extends E> elements) {
        Object[] copy = elements(values, elements);
        return new ScriptArrayList<>(values, copy, copy.length);
    }

    public static <E> Deque<E> newArrayDeque(Values values) {
        values.meter.step();
        return new ScriptDeque<>(values);
    }

    /** As in Java, no number is refused. */
    public static <E> Deque<E> newArrayDeque(Values values, int capacity) {
        return newArrayDeque(values);
    }

    public static <E> Deque<E> newArrayDeque(Values values, Collection<? extends E> elements) {
        return filled(newArrayDeque(values), elements);
    }

    public static <E> Set<E> newHashSet(Values values) {
        values.meter.step();
        return new ScriptHashSet<>(values);
    }

    public static <E> Set<E> newHashSet(Values values, int capacity) {
        checkCapacity(capacity);
        return newHashSet(values);
    }

    public static <E> Set<E> newHashSet(Values values, Collection<? extends E> elements) {
        return filled(newHashSet(values), elements);
    }

    public static <E> Set<E> newLinkedHashSet(Values values) {
        values.meter.step();
        return new ScriptLinkedHashSet<>(values);
    }

    public static <E> Set<E> newLinkedHashSet(Values values, int capacity) {
        checkCapacity(capacity);
        return newLinkedHashSet(values);
    }

    public static <E> Set<E> newLinkedHashSet(Values values, Collection<? extends E> elements) {
        return filled(newLinkedHashSet(values), elements);
    }

    public static <K, V> Map<K, V> newHashMap(Values values) {
        values.meter.step();
        return new ScriptHashMap<>(values);
    }

    public static <K, V> Map<K, V> newHashMap(Values values, int capacity) {
        checkCapacity(capacity);
        return newHashMap(values);
    }

    public static <K, V> Map<K, V> newHashMap(Values values, Map<? extends K, ? extends V> entries) {
        return filled(newHashMap(values), entries);
    }

    public static <K, V> Map<K, V> newLinkedHashMap(Values values) {
        values.meter.step();
        return new ScriptLinkedHashMap<>(values);
    }

    public static <K, V> Map<K, V> newLinkedHashMap(Values values, int capacity) {
        checkCapacity(capacity);
        return newLinkedHashMap(values);
    }

    public static <K, V> Map<K, V> newLinkedHashMap(Values values, Map<? extends K, ? extends V> entries) {
        return filled(newLinkedHashMap(values), entries);
    }

    public static <K, V> Map<K, V> newTreeMap(Values values) {
        return new ScriptTreeMap<>(values, null);
    }

    /** @param order can be null for the natural order */
    public static <K, V> Map<K, V> newTreeMap(Values values, Comparator<? super K> order) {
        return new ScriptTreeMap<>(values, ScriptComparators.isNatural(order) ? null : order);
    }

    public static <K, V> Map<K, V> newTreeMap(Values values, Map<? extends K, ? extends V> entries) {
        return filled(newTreeMap(values), entries);
    }

    private static void checkCapacity(int capacity) {
        if (capacity < 0) {throw new IllegalArgumentException("Illegal initial capacity: " + capacity);}
    }

    private static <E, C extends Collection<E>> C filled(C target, Collection<? extends E> elements) {
        target.addAll(elements);
        return target;
    }

    private static <K, V> Map<K, V> filled(Map<K, V> target, Map<? extends K, ? extends V> entries) {
        target.putAll(entries);
        return target;
    }

    private static Object[] elements(Values values, Collection<?> collection) {
        values.meter.step();
        return ScriptCollection.known(collection).elements();
    }

    private static Object[] copy(Values values, Object[] array) {
        values.meter.step();
        values.meter.object(array.length);
        values.meter.bulk(array.length);
        Object[] copy = new Object[array.length];
        System.arraycopy(array, 0, copy, 0, copy.length);
        return copy;
    }

    // List, Set, Map and Map.Entry

    public static <E> List<E> listOf(Values values, Object... elements) {
        return new FixedList<>(values, copy(values, elements), true);
    }

    public static <E> List<E> listCopyOf(Values values, Collection<? extends E> elements) {
        return new FixedList<>(values, elements(values, elements), true);
    }

    public static <E> Set<E> setOf(Values values, Object... elements) {
        return new KeySet.Fixed<>(values, copy(values, elements), true, true);
    }

    public static <E> Set<E> setCopyOf(Values values, Collection<? extends E> elements) {
        return new KeySet.Fixed<>(values, elements(values, elements), true, false);
    }

    /** @param keysAndValues in turn */
    public static <K, V> Map<K, V> mapOf(Values values, Object... keysAndValues) {
        return new FixedMap<>(values, copy(values, keysAndValues), true, true);
    }

    public static <K, V> Map<K, V> mapOfEntries(Values values, Object... entries) {
        return ofEntries(values, copy(values, entries));
    }

    public static <K, V> Map<K, V> mapCopyOf(Values values, Map<? extends K, ? extends V> map) {
        values.meter.step();
        return ofEntries(values, ScriptMap.known(map).entries());
    }

    private static <K, V> Map<K, V> ofEntries(Values values, Object[] entries) {
        values.meter.object(2L * entries.length);
        values.meter.bulk(2L * entries.length);
        Object[] keysAndValues = new Object[2 * entries.length];
        for (int i = 0; i < entries.length; i++) {
            ScriptEntry<?, ?> entry = (ScriptEntry<?, ?>) Objects.requireNonNull(entries[i]);
            keysAndValues[2 * i]     = entry.key;
            keysAndValues[2 * i + 1] = entry.value();
        }
        return new FixedMap<>(values, keysAndValues, true, true);
    }

    public static <K, V> Map.Entry<K, V> mapEntry(Values values, Object key, Object value) {
        values.meter.step();
        return new ScriptEntry.Fixed<>(values, Objects.requireNonNull(key), Objects.requireNonNull(value));
    }

    public static <K, V> Map.Entry<K, V> entryCopyOf(Values values, Map.Entry<? extends K, ? extends V> entry) {
        ScriptEntry<?, ?> known = (ScriptEntry<?, ?>) Objects.requireNonNull(entry);
        return mapEntry(values, known.key, known.value());
    }

    // Arrays

    /** A change of the list is one of the array, and the other way round. */
    public static <E> List<E> asList(Values values, Object[] array) {
        values.meter.step();
        return new ArrayView<>(values, Objects.requireNonNull(array));
    }

    // Collections

    public static <E> List<E> emptyList(Values values) {
        values.meter.step();
        return new FixedList<>(values, ScriptList.NONE, false);
    }

    public static <E> Set<E> emptySet(Values values) {
        values.meter.step();
        return new KeySet.Fixed<>(values, ScriptList.NONE, false, true);
    }

    public static <K, V> Map<K, V> emptyMap(Values values) {
        values.meter.step();
        return new FixedMap<>(values, ScriptList.NONE, false, true);
    }

    public static <E> List<E> singletonList(Values values, Object element) {
        return nCopies(values, 1, element);
    }

    public static <E> Set<E> singleton(Values values, Object element) {
        values.meter.step();
        return new KeySet.Fixed<>(values, new Object[] {element}, false, true);
    }

    public static <K, V> Map<K, V> singletonMap(Values values, Object key, Object value) {
        values.meter.step();
        return new FixedMap<>(values, new Object[] {key, value}, false, true);
    }

    /** In Java this costs the same for any number. Here each element is charged, as memory too. */
    public static <E> List<E> nCopies(Values values, int number, Object element) {
        values.meter.step();
        if (number < 0) {throw new IllegalArgumentException("List length = " + number);}
        values.meter.object(number);
        values.meter.bulk(number);
        Object[] elements = new Object[number];
        Arrays.fill(elements, element);
        return new FixedList<>(values, elements, false);
    }

    /** {@code addAll} does it as a whole, also for a collection of the host. */
    public static <E> boolean addAll(Values values, Collection<? super E> target, Object... elements) {
        ScriptCollection.known(target);
        return target.addAll(new FixedList<>(values, copy(values, elements), false));
    }

    public static <E> void sort(Values values, List<E> list) {
        sort(values, list, null);
    }

    /** @param order can be null for the natural order */
    public static <E> void sort(Values values, List<E> list, Comparator<? super E> order) {
        values.meter.step();
        ScriptCollection.known(list);
        list.sort(order);
    }

    public static void reverse(Values values, List<?> list) {
        values.meter.step();
        ((ScriptList<?>) ScriptCollection.known(list)).reverse();
    }

    public static <E> E min(Values values, Collection<? extends E> collection) {
        return first(values, collection, null, 1);
    }

    /** @param order can be null for the natural order */
    public static <E> E min(Values values, Collection<? extends E> collection, Comparator<? super E> order) {
        return first(values, collection, order, 1);
    }

    public static <E> E max(Values values, Collection<? extends E> collection) {
        return first(values, collection, null, -1);
    }

    /** @param order can be null for the natural order */
    public static <E> E max(Values values, Collection<? extends E> collection, Comparator<? super E> order) {
        return first(values, collection, order, -1);
    }

    private static <E> E first(Values values, Collection<? extends E> collection, Comparator<? super E> order, int sign) {
        if (order != null) {ScriptObjects.function(order);}
        ScriptCollection<?> known    = ScriptCollection.known(collection);
        Object[]            elements = elements(values, collection);
        if (elements.length == 0) {throw new NoSuchElementException();}
        Object found = elements[0];
        known.lock();
        try {
            for (int i = 1; i < elements.length; i++) {
                values.meter.step();
                int result = order == null ? values.compare(elements[i], found) : order.compare(ScriptMap.cast(elements[i]), ScriptMap.cast(found));
                if (sign > 0 ? result < 0 : result > 0) {found = elements[i];}
            }
        } finally {
            known.unlock();
        }
        return ScriptMap.cast(found);
    }

    public static int frequency(Values values, Collection<?> collection, Object object) {
        ScriptCollection<?> known    = ScriptCollection.known(collection);
        Object[]            elements = elements(values, collection);
        int                 result   = 0;
        known.lock();
        try {
            for (Object element : elements) {
                if (values.equal(object, element)) {result++;}
            }
        } finally {
            known.unlock();
        }
        return result;
    }

    /** As Java does, asks a set rather than a list, and else the larger one. A {@code List.of} can refuse to be asked for null. */
    public static boolean disjoint(Values values, Collection<?> left, Collection<?> right) {
        values.meter.step();
        ScriptCollection<?> asked = ScriptCollection.known(right);
        ScriptCollection<?> each  = ScriptCollection.known(left);
        if (left instanceof Set || !(right instanceof Set) && each.count() > asked.count()) {
            ScriptCollection<?> other = asked;
            asked = each;
            each  = other;
        }
        if (!(asked instanceof Set) && (each.count() == 0 || asked.count() == 0)) {return true;}
        each.lock();
        asked.lock();
        try {
            for (Iterator<?> all = each.iterator(); all.hasNext(); ) {
                if (asked.contains(all.next())) {return false;}
            }
            return true;
        } finally {
            asked.unlock();
            each.unlock();
        }
    }
}
