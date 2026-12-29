package org.mvel3.sandbox.runtime;

import java.util.Comparator;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.TreeMap;

/** What a script gets for {@link TreeMap}. It has one of the JDK inside, which does nothing with a key but compare it, by a comparator that charges. */
final class ScriptTreeMap<K, V> extends ScriptMap<K, V> {

    private final boolean                     isNatural;
    private final TreeMap<Object, Node<K, V>> tree;

    /** @param comparator null for the natural order */
    ScriptTreeMap(Values values, Comparator<? super K> comparator) {
        super(values);
        this.isNatural = comparator == null;
        this.tree      = new TreeMap<>(isNatural ? values::compare : (l, r) -> {
            meter.step();
            return comparator.compare(cast(l), cast(r));
        });
    }

    boolean isNatural() {
        return isNatural;
    }

    @Override
    int count() {
        return tree.size();
    }

    @Override
    Node<K, V> find(Object key) {
        if (isNatural) {Objects.requireNonNull(key);}
        return tree.get(key);
    }

    @Override
    void insert(Object key, int hash, Object value) {
        meter.object(14); // our node and that of the tree
        locks++;
        try {
            tree.put(key, new Node<>(this, key, 0, value));
        } finally {
            locks--;
        }
        changes++;
    }

    @Override
    void delete(Node<K, V> node) {
        locks++;
        try {
            tree.remove(node.key);
        } finally {
            locks--;
        }
        changes++;
    }

    @Override
    void deleteMarked(boolean[] marks) {
        meter.steps(marks.length);
        int i = 0;
        for (Iterator<Node<K, V>> all = tree.values().iterator(); all.hasNext(); ) {
            all.next();
            if (marks[i++]) {all.remove();}
        }
        changes++;
    }

    @Override
    void deleteAll() {
        tree.clear();
        changes++;
    }

    @Override
    Iterator<Node<K, V>> nodes() {
        Iterator<Node<K, V>> all = tree.values().iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return all.hasNext();
            }

            @Override
            public Node<K, V> next() {
                return all.next();
            }

            @Override
            public void remove() {
                meter.step();
                all.remove();
                changes++;
            }
        };
    }

    // What TreeMap has beyond Map

    private Entry<K, V> copyOf(Map.Entry<Object, Node<K, V>> entry) {
        return entry == null ? null : new ScriptEntry.Fixed<>(values, entry.getValue().key, entry.getValue().value);
    }

    private static <K, V> K keyOf(Map.Entry<Object, Node<K, V>> entry) {
        return entry == null ? null : cast(entry.getValue().key);
    }

    private K keyOrThrow(Map.Entry<Object, Node<K, V>> entry) {
        meter.step();
        if (entry == null) {throw new NoSuchElementException();}
        return keyOf(entry);
    }

    private interface Search<K, V> {
        Map.Entry<Object, Node<K, V>> in(TreeMap<Object, Node<K, V>> tree);
    }

    private Map.Entry<Object, Node<K, V>> search(Object key, Search<K, V> search) {
        meter.step();
        if (isNatural) {Objects.requireNonNull(key);}
        locks++;
        try {
            return search.in(tree);
        } finally {
            locks--;
        }
    }

    public K firstKey() {
        return keyOrThrow(tree.firstEntry());
    }

    public K lastKey() {
        return keyOrThrow(tree.lastEntry());
    }

    public Entry<K, V> firstEntry() {
        meter.step();
        return copyOf(tree.firstEntry());
    }

    public Entry<K, V> lastEntry() {
        meter.step();
        return copyOf(tree.lastEntry());
    }

    public Entry<K, V> pollFirstEntry() {
        return poll(tree.firstEntry(), false);
    }

    public Entry<K, V> pollLastEntry() {
        return poll(tree.lastEntry(), true);
    }

    private Entry<K, V> poll(Map.Entry<Object, Node<K, V>> entry, boolean isLast) {
        meter.step();
        checkChange();
        if (entry == null) {return null;}
        Entry<K, V> result = copyOf(entry);
        if (isLast) {
            tree.pollLastEntry();
        } else {
            tree.pollFirstEntry();
        }
        changes++;
        return result;
    }

    public Entry<K, V> lowerEntry(K key) {
        return copyOf(search(key, t -> t.lowerEntry(key)));
    }

    public K lowerKey(K key) {
        return keyOf(search(key, t -> t.lowerEntry(key)));
    }

    public Entry<K, V> floorEntry(K key) {
        return copyOf(search(key, t -> t.floorEntry(key)));
    }

    public K floorKey(K key) {
        return keyOf(search(key, t -> t.floorEntry(key)));
    }

    public Entry<K, V> ceilingEntry(K key) {
        return copyOf(search(key, t -> t.ceilingEntry(key)));
    }

    public K ceilingKey(K key) {
        return keyOf(search(key, t -> t.ceilingEntry(key)));
    }

    public Entry<K, V> higherEntry(K key) {
        return copyOf(search(key, t -> t.higherEntry(key)));
    }

    public K higherKey(K key) {
        return keyOf(search(key, t -> t.higherEntry(key)));
    }
}
