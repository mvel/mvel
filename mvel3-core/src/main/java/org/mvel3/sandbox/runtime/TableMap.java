package org.mvel3.sandbox.runtime;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A hash table that keeps the order in which keys were added, so a script does the same on each run.
 *
 * <p>Keys with equal hashes are in one chain, and each entry of it that is looked at is charged, so such keys need no other protection. All entries are linked as well, so going through them does not depend on
 * how large the map once was.
 */
abstract class TableMap<K, V> extends ScriptMap<K, V> {

    private static final int FIRST_CAPACITY = 16;

    private Node<K, V>[] buckets = buckets(FIRST_CAPACITY);
    private Node<K, V>   first;
    private Node<K, V>   last;
    private int          size;

    TableMap(Values values) {
        super(values);
        meter.step();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Node<K, V>[] buckets(int capacity) {
        meter.object(capacity);
        meter.bulk(capacity);
        return new Node[capacity];
    }

    private int hash(Object key) {
        int hash = values.hash(key);
        return hash ^ hash >>> 16;
    }

    @Override
    final int count() {
        return size;
    }

    @Override
    final Node<K, V> find(Object key) {
        int hash = hash(key);
        Node<K, V> found = null;
        for (Node<K, V> node = buckets[hash & buckets.length - 1]; node != null && found == null; node = node.nextInBucket) {
            if (node.hash != hash) {
                meter.step();
            } else if (values.equal(key, node.key)) {
                found = node;
            }
        }
        lastPlace = hash; // only now, as an equals of the script can look for something in this map too
        return found;
    }

    @Override
    final Object insert(Object key, long hash, Object value) {
        meter.object(7);
        if (size >= buckets.length - (buckets.length >> 2)) {grow();}
        Node<K, V> node = new Node<>(this, key, (int) hash, value);
        intoBucket(node);
        node.before = last;
        if (last == null) {
            first = node;
        } else {
            last.after = node;
        }
        last = node;
        size++;
        changes++;
        return value;
    }

    private void intoBucket(Node<K, V> node) {
        int index = node.hash & buckets.length - 1;
        node.nextInBucket = buckets[index];
        buckets[index]    = node;
    }

    private void grow() {
        meter.steps(size >> 3);
        buckets = buckets(buckets.length * 2);
        for (Node<K, V> node = first; node != null; node = node.after) {intoBucket(node);}
    }

    @Override
    final void delete(Node<K, V> node, long place) {
        int        index    = node.hash & buckets.length - 1;
        Node<K, V> previous = null;
        for (Node<K, V> n = buckets[index]; n != node; n = n.nextInBucket) {
            meter.step();
            previous = n;
        }
        if (previous == null) {
            buckets[index] = node.nextInBucket;
        } else {
            previous.nextInBucket = node.nextInBucket;
        }
        unlink(node);
        changes++;
    }

    private void unlink(Node<K, V> node) {
        if (node.before == null) {
            first = node.after;
        } else {
            node.before.after = node.after;
        }
        if (node.after == null) {
            last = node.before;
        } else {
            node.after.before = node.before;
        }
        size--;
    }

    @Override
    final void deleteMarked(boolean[] marks, Object[] nodes) {
        meter.steps(size >> 3);
        buckets = buckets(buckets.length);
        int i = 0;
        for (Node<K, V> node = first; node != null; node = node.after) {
            if (marks[i++]) {
                unlink(node);
            } else {
                intoBucket(node);
            }
        }
        changes++;
    }

    @Override
    final void deleteAll() {
        buckets = buckets(FIRST_CAPACITY);
        first   = null;
        last    = null;
        size    = 0;
        changes++;
    }

    @Override
    final Iterator<Node<K, V>> nodes() {
        return new Iterator<>() {
            private Node<K, V> next = first;
            private Node<K, V> current;

            @Override
            public boolean hasNext() {
                return next != null;
            }

            @Override
            public Node<K, V> next() {
                if (next == null) {throw new NoSuchElementException();}
                current = next;
                next    = next.after;
                return current;
            }

            @Override
            public void remove() {
                delete(current, UNKNOWN);
            }
        };
    }
}
