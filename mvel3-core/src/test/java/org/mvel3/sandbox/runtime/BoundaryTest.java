package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What comes in from the host, for reading, and what goes out to it. */
@Timeout(60)
class BoundaryTest extends LikeJava {

    /** An ordinary class of the host, with the equals of Object. */
    static class Line {}

    /** One with methods of its own. */
    record Key(int id) implements Comparable<Key> {
        @Override
        public int compareTo(Key other) {
            return Integer.compare(id, other.id);
        }
    }

    /** Lets ordinary objects of the host through, and nothing else. */
    static final Others HOST_OBJECTS = new Others() {
        @Override
        public boolean equal(Object left, Object right) {
            return Others.REFUSE.equal(left, right);
        }

        @Override
        public int hash(Object object) {
            return Others.REFUSE.hash(object);
        }

        @Override
        public int compare(Object left, Object right) {
            return Others.REFUSE.compare(left, right);
        }

        @Override
        public String text(Object object) {
            return Others.REFUSE.text(object);
        }

        @Override
        public Object leave(Object object) {
            if (object.getClass().isHidden()) {return Others.REFUSE.leave(object);}
            return object;
        }

        @Override
        public void checkKey(Object key) {
            if (key.getClass().isHidden() || !Values.isComparedByIdentity(key)) {Others.REFUSE.checkKey(key);}
        }
    };

    private final Boundary boundary = boundary(Limits.DEFAULT);

    private static Boundary boundary(Limits limits) {
        return new Boundary(new Values(Meter.open(limits), HOST_OBJECTS), 20);
    }

    private ScriptArrayList<Object> list(Object... elements) {
        return new ScriptArrayList<>(boundary.values, elements.clone(), elements.length);
    }

    @SuppressWarnings("unchecked")
    private <T> T in(Object object) {
        return (T) boundary.enter(object);
    }

    private static List<Function<Object[], Collection<Object>>> collections() {
        return List.of(e -> new ArrayList<>(Arrays.asList(e)), e -> new LinkedList<>(Arrays.asList(e)), Arrays::asList, e -> Collections.unmodifiableList(Arrays.asList(e)), e -> new LinkedHashSet<>(Arrays.asList(e)),
                       e -> new ArrayDeque<>(Arrays.stream(e).filter(x -> x != null).toList()), e -> keys(e).values(), e -> keys(e).keySet());
    }

    private static Map<Object, Object> keys(Object[] elements) {
        Map<Object, Object> map = new LinkedHashMap<>();
        for (Object element : elements) {map.put(element, element);}
        return map;
    }

    @Test
    void viewsReadLikeTheCollection() {
        Boundary many = boundary(MANY);
        for (int seed = 0; seed < SEEDS; seed++) {
            Random random = new Random(seed);
            for (Function<Object[], Collection<Object>> make : collections()) {
                Collection<Object> host = make.apply(some(random, 40));
                @SuppressWarnings("unchecked")
                Collection<Object> view    = (Collection<Object>) many.enter(host);
                Object             element = POOL[random.nextInt(POOL.length)];
                Object[]           asked   = some(random, 3);
                assertThat(view.toArray()).isEqualTo(host.toArray());
                assertThat(new ArrayList<>(Arrays.asList(view.toArray()))).isEqualTo(loop(view)).isEqualTo(loop(host));
                assertThat(view.toString()).isEqualTo(host.toString());
                assertThat(view.size()).isEqualTo(host.size());
                assertThat(view.contains(element)).isEqualTo(host.contains(element));
                assertThat(view.containsAll(new ScriptArrayList<>(many.values, asked, asked.length))).isEqualTo(host.containsAll(Arrays.asList(asked)));
                if (!(host instanceof Deque && !(host instanceof List)) && (host instanceof List || host instanceof Set)) {
                    Object same = many.enter(host instanceof List ? new ArrayList<>(host) : new LinkedHashSet<>(host));
                    assertThat(view.equals(same) && same.equals(view)).isTrue();
                }
                if (host instanceof List || host instanceof Set) {assertThat(view.hashCode()).isEqualTo(host.hashCode());}
                if (host instanceof List<Object> list) {
                    List<?> listView = (List<?>) view;
                    int     from     = random.nextInt(list.size() + 1);
                    assertThat(listView.lastIndexOf(element)).isEqualTo(list.lastIndexOf(element));
                    assertThat(listView.indexOf(element)).isEqualTo(list.indexOf(element));
                    assertThat(listView.subList(from, list.size()).toString()).isEqualTo(list.subList(from, list.size()).toString());
                    assertThat(listView.subList(from, list.size()).toArray()).isEqualTo(list.subList(from, list.size()).toArray());
                    for (int i = 0; i < list.size(); i++) {
                        int index = random.nextInt(list.size());
                        assertThat((Object) listView.get(index)).isEqualTo(list.get(index));
                    }
                    assertThatThrownBy(() -> listView.get(list.size())).isInstanceOf(IndexOutOfBoundsException.class);
                }
                if (host instanceof Deque<Object> deque) {
                    Deque<?> dequeView = (Deque<?>) view;
                    for (Function<Deque<?>, Object> call : List.<Function<Deque<?>, Object>>of(Deque::peek, Deque::peekFirst, Deque::peekLast, Deque::getFirst, Deque::getLast, Deque::element, d -> loop(ScriptMap.<Deque<Object>>cast(d)::descendingIterator))) {
                        assertThat(ValuesTest.outcome(() -> call.apply(dequeView))).isEqualTo(ValuesTest.outcome(() -> call.apply(deque)));
                    }
                }
            }
        }
    }

    private static List<Object> loop(Iterable<?> all) {
        List<Object> seen = new ArrayList<>();
        for (Object element : all) {seen.add(element);}
        return seen;
    }

    @Test
    void mapsReadLikeTheMap() {
        Map<String, Integer> ignoresCase = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ignoresCase.put("a", 1);
        Map<Object, Object> withNulls = new HashMap<>();
        withNulls.put(null, 1);
        withNulls.put("n", null);
        List<Map<?, ?>> maps = List.of(ignoresCase, withNulls, Map.of("a", 1), new TreeMap<>(Map.of(1, 2)), new ConcurrentHashMap<>(Map.of("a", 2)), Collections.unmodifiableMap(ignoresCase), new HashMap<>());
        for (Map<?, ?> host : maps) {
            Map<Object, Object> view = in(host);
            for (Object key : new Object[] {null, "a", "A", "n", 1, 1L, 2}) {
                Object expected = ValuesTest.outcome(() -> host.get(key)) instanceof Integer found ? found : null;
                assertThat(view.get(key)).as("%s of %s", key, host).isEqualTo(expected);
                Object contains = ValuesTest.outcome(() -> host.containsKey(key));
                assertThat(view.containsKey(key)).isEqualTo(contains == Boolean.TRUE);
                assertThat(view.keySet().contains(key)).isEqualTo(contains == Boolean.TRUE);
                assertThat(in(host.keySet()).equals(view.keySet())).isTrue();
            }
            assertThat(view.toString()).isEqualTo(host.toString());
            assertThat(view.hashCode()).isEqualTo(host.hashCode());
            assertThat(view.size()).isEqualTo(host.size());
            assertThat(view.containsValue(1)).isEqualTo(host.values().stream().anyMatch(v -> Integer.valueOf(1).equals(v)));
            assertThat(view.getOrDefault("none", 7)).isEqualTo(7);
            ScriptHashMap<Object, Object> copy = new ScriptHashMap<>(boundary.values);
            copy.putAll(view);
            assertThat(view.equals(copy) && copy.equals(view)).isTrue();
        }
    }

    @Test
    void whatIsInsideIsAViewToo() {
        List<Object>        inner = new ArrayList<>(List.of(1));
        Map<Object, Object> host  = new HashMap<>(Map.of("k", inner));
        Map<Object, Object> view  = in(host);
        List<Object>        list  = in(List.of(inner));

        List<Object> reached = Arrays.asList(view.get("k"), view.values().iterator().next(), view.entrySet().iterator().next().getValue(), list.get(0), list.iterator().next(), list.subList(0, 1).get(0), list.toArray()[0],
                                             BoundaryTest.this.<Optional<?>>in(Optional.of(inner)).get(), BoundaryTest.this.<Object[]>in(new Object[] {inner})[0], BoundaryTest.this.<Map.Entry<?, ?>>in(Map.entry(1, inner)).getValue(),
                                             BoundaryTest.this.<List<?>[]>in(new List<?>[] {inner})[0], BoundaryTest.this.<Deque<?>>in(new ArrayDeque<>(List.of(inner))).peekLast());

        assertThat(reached).allMatch(element -> element == in(inner), "the same view");
        assertThat((Object) in(inner)).isInstanceOf(HostList.class);
        assertThatThrownBy(() -> in(new ArrayList<?>[] {new ArrayList<>()})).isInstanceOf(SecurityException.class).hasMessageContaining("Use a list");
    }

    @Test
    void whatIsNoCollectionComesInAsItIs() {
        Line line = new Line();
        for (Object object : new Object[] {null, 1, "a", line, Limit.STEPS, Optional.empty(), new StringBuilder()}) {assertThat((Object) in(object)).isSameAs(object);}
        ScriptArrayList<Object> own = list(1);
        assertThat((Object) in(own)).isSameAs(own);
        Object other = new ScriptArrayList<>(ValuesTest.values(Limits.DEFAULT));
        assertThatThrownBy(() -> in(other)).isInstanceOf(SecurityException.class).hasMessage("A collection of another evaluation");
        assertThatThrownBy(() -> boundary.result(other)).isInstanceOf(SecurityException.class).hasMessage("A collection of another evaluation");
    }

    /** Each method that changes something, by its name and with arguments that fit. */
    @Test
    void nothingChangesACollectionOfTheHost() {
        List<Consumer<Collection<Object>>> changes = List.of(c -> c.add(1), c -> c.remove(1), Collection::clear, c -> c.addAll(list(1)), c -> c.removeAll(list(1)), c -> c.retainAll(list()), c -> c.removeIf(Made.predicate(e -> true)), c -> {
            Iterator<Object> all = c.iterator();
            all.next();
            all.remove();
        });
        List<Consumer<List<Object>>> listChanges = List.of(l -> l.add(0, 1), l -> l.addAll(0, list(1)), l -> l.set(0, 5), l -> l.remove(0), l -> l.sort(null), l -> l.replaceAll(Made.operator(e -> 5)), l -> l.subList(0, 1).clear(),
                                                           l -> l.subList(0, 2).set(0, 5), l -> l.subList(0, 2).sort(null), l -> l.subList(0, 2).add(5), l -> l.subList(0, 2).replaceAll(Made.operator(e -> 5)));
        List<Consumer<Deque<Object>>> dequeChanges = List.of(d -> d.addFirst(1), d -> d.addLast(1), d -> d.offer(1), d -> d.offerFirst(1), d -> d.offerLast(1), d -> d.push(1), Deque::pop, Deque::poll, Deque::pollFirst,
                                                             Deque::pollLast, Deque::remove, Deque::removeFirst, Deque::removeLast, d -> d.removeFirstOccurrence(1), d -> d.removeLastOccurrence(1), d -> {
            Iterator<Object> all = d.descendingIterator();
            all.next();
            all.remove();
        });
        for (Function<Object[], Collection<Object>> make : collections()) {
            Collection<Object> host = make.apply(new Object[] {1, 2, 3});
            Collection<Object> view = in(host);
            for (Consumer<Collection<Object>> change : changes) {assertReadOnly(() -> change.accept(view));}
            if (view instanceof List<Object> list) {for (Consumer<List<Object>> change : listChanges) {assertReadOnly(() -> change.accept(list));}}
            if (view instanceof Deque<Object> deque) {for (Consumer<Deque<Object>> change : dequeChanges) {assertReadOnly(() -> change.accept(deque));}}
            assertThat(host.toString()).isEqualTo("[1, 2, 3]");
        }

        List<Consumer<Map<Object, Object>>> mapChanges = List.of(m -> m.put(1, 5), m -> m.put(9, 5), m -> m.remove(1), m -> m.remove(1, 1), Map::clear, m -> m.putAll(new ScriptHashMap<>(boundary.values)), m -> m.putIfAbsent(9, 1),
                m -> m.replace(1, 5), m -> m.replace(1, 1, 5), m -> m.replaceAll(Made.biFunction((k, v) -> 5)), m -> m.computeIfAbsent(9, Made.function(k -> 1)), m -> m.computeIfPresent(1, Made.biFunction((k, v) -> 5)), m -> m.compute(1, Made.biFunction((k, v) -> 5)),
                m -> m.merge(1, 1, Made.biFunction((a, b) -> 5)), m -> m.entrySet().iterator().next().setValue(5), m -> m.entrySet().forEach(Made.consumer(e -> e.setValue(5))));
        Map<Object, Object> host = keys(new Object[] {1, 2, 3});
        Map<Object, Object> view = in(host);
        for (Consumer<Map<Object, Object>> change : mapChanges) {assertReadOnly(() -> change.accept(view));}
        for (Collection<Object> part : List.<Collection<Object>>of(view.keySet(), view.values(), ScriptMap.cast(view.entrySet()))) {
            for (Consumer<Collection<Object>> change : changes) {assertReadOnly(() -> change.accept(part));}
        }
        assertThat(host).hasToString("{1=1, 2=2, 3=3}");
        Map.Entry<Object, Object> entry = in(new AbstractMap.SimpleEntry<>(1, 1));
        assertThatThrownBy(() -> entry.setValue(2)).isInstanceOf(UnsupportedOperationException.class);
    }

    private static void assertReadOnly(Runnable change) {
        assertThatThrownBy(change::run).isInstanceOf(UnsupportedOperationException.class);
    }

    /** The keys of a map of the host decide themselves what equals means, so that code would run without a grant. */
    @Test
    void codeOfTheHostDoesNotRunForAKeyWithoutAGrant() {
        Map<Object, Object> host = in(new HashMap<>(Map.of(new Key(1), 1)));
        Set<Object>         set  = in(new TreeSet<>(Set.of(new Key(1))));
        Key                 key  = new Key(1);
        for (Object asked : List.of(key, list(key), Optional.of(key), in(List.of(key)))) {
            assertThatThrownBy(() -> host.get(asked)).isInstanceOf(SecurityException.class).hasMessageContaining("is not granted");
            assertThatThrownBy(() -> set.contains(asked)).isInstanceOf(SecurityException.class).hasMessageContaining("is not granted");
        }
        Line                line  = new Line();
        Map<Object, Object> lines = in(new HashMap<>(Map.of(line, 1, List.of(1, 2), 2)));
        assertThat(lines.get(line)).isEqualTo(1);
        assertThat(lines.get(new Line())).isNull();
        assertThat(lines.get(list(1, 2))).isEqualTo(2);
        assertThat(lines.get(in(List.of(1, 2)))).isEqualTo(2);
        assertThat(BoundaryTest.this.<List<Object>>in(List.of(line)).contains(line)).isTrue();
    }

    /** A class of the host that notes each call. */
    static final class Noted {
        static int calls;

        @Override
        public boolean equals(Object other) {
            calls++;
            return this == other;
        }

        @Override
        public int hashCode() {
            calls++;
            return 1;
        }
    }

    /** Some collections of the JDK call equals of what is in them, not of what is searched. */
    @Test
    void anOrdinaryKeyRunsNoCodeOfTheHost() {
        Noted               one     = new Noted();
        Noted               two     = new Noted();
        Map<Object, Object> table   = new java.util.Hashtable<>(Map.of(one, 1));
        Map<Object, Object> byValue = new HashMap<>(Map.of("a", one));
        Map<Object, Object> bySet   = new HashMap<>();
        Set<Object>         inner   = new LinkedHashSet<>(List.of(one));
        bySet.put(inner, 1);
        List<Object>  hosts = List.of(Set.of(one, two), table, table.keySet(), byValue.entrySet(), byValue, bySet, new HashMap<>(Map.of(one, 1)), Map.of(one, 1));
        ScriptHashSet<Object> set = new ScriptHashSet<>(boundary.values);
        set.add(1);
        List<Object> keys = List.of(1, "a", set, list(set), Optional.of(set), new ScriptEntry.Fixed<>(boundary.values, "a", 5), new ScriptEntry.Fixed<>(boundary.values, 1, 1));
        Noted.calls = 0;
        for (Object host : hosts) {
            Object view = in(host);
            for (Object key : keys) {
                // that a class refuses to be compared is right as well, as long as its code does not run
                ValuesTest.outcome(() -> view instanceof Map<?, ?> map ? map.get(key) : ((Set<?>) view).contains(key));
                ValuesTest.outcome(() -> view instanceof Map<?, ?> map ? map.containsKey(key) : null);
                ValuesTest.outcome(() -> view instanceof Map<?, ?> map ? map.entrySet().contains(key) : null);
            }
        }
        assertThat(Noted.calls).isZero();
        assertThat(BoundaryTest.this.<Map<Object, Object>>in(new HashMap<>(Map.of(Set.of(1), 7))).get(set)).isEqualTo(7);
        assertThat(BoundaryTest.this.<Set<Object>>in(Set.of("a", "b")).contains("b")).isTrue();
        assertThat(BoundaryTest.this.<Map<Object, Object>>in(new java.util.Hashtable<>(Map.of("a", 1))).get("a")).isEqualTo(1);
        assertThat(BoundaryTest.this.<Set<Object>>in(Map.of("a", 5).entrySet()).contains(new ScriptEntry.Fixed<>(boundary.values, "a", 5))).isTrue();
    }

    @Test
    void askingWhetherAKeyIsThereDoesOnlyThat() {
        Map<Object, Object> lazy = new HashMap<>() {
            private static final long serialVersionUID = 1L;

            @Override
            public Object get(Object key) {
                return computeIfAbsent(key, k -> "loaded");
            }
        };
        Map<Object, Object> view = in(lazy);
        assertThat(view.containsKey("q")).isFalse();
        assertThat(view.keySet().contains("q")).isFalse();
        assertThat(view.entrySet().contains(new ScriptEntry.Fixed<>(boundary.values, "q", "loaded"))).isFalse();
        assertThat(lazy).isEmpty();
        assertThat(view.get("q")).isEqualTo("loaded"); // as for the host itself
        Map<Object, Object> byAccess = new LinkedHashMap<>(16, 0.75f, true);
        byAccess.put(1, 1);
        byAccess.put(2, 2);
        BoundaryTest.this.<Map<Object, Object>>in(byAccess).containsKey(1);
        assertThat(byAccess).hasToString("{1=1, 2=2}");
    }

    @Test
    void keysOfTheHostAreFoundAgain() {
        Deque<Object>       deque = new ArrayDeque<>();
        Map<Object, Object> view  = in(new HashMap<>(Map.of(deque, 1)));
        assertThat(view.get(view.keySet().iterator().next())).isEqualTo(1);
        List<Object>        list     = new ArrayList<>();
        Map<Object, Object> identity = new java.util.IdentityHashMap<>();
        identity.put(list, 2);
        assertThat(BoundaryTest.this.<Map<Object, Object>>in(identity).get(in(list))).isEqualTo(2);
    }

    /** What a host needs to know of a class in a sorted map is compareTo, not hashCode. */
    @Test
    void aSortedMapNeedsNoHash() {
        Boundary own = new Boundary(new Values(Meter.open(Limits.DEFAULT), new Others() {
            @Override
            public boolean equal(Object left, Object right) {
                return Others.REFUSE.equal(left, right);
            }

            @Override
            public int hash(Object object) {
                return Others.REFUSE.hash(object);
            }

            @Override
            public int compare(Object left, Object right) {
                return ((Key) left).compareTo((Key) right);
            }

            @Override
            public String text(Object object) {
                return Others.REFUSE.text(object);
            }

            @Override
            public void checkKey(Object key) {}
        }), 20);
        assertThat(ScriptMap.<Map<Object, Object>>cast(own.enter(new TreeMap<>(Map.of(new Key(1), 5)))).get(new Key(1))).isEqualTo(5);
    }

    /** The size of some classes takes long, and so does an iterator of a map that was large once. */
    @Test
    void theClockIsReadWhereAStepCanBeSlow() {
        long[] now = {0};
        List<Function<Boundary, Object>> calls = List.of(b -> ((List<?>) b.enter(Collections.unmodifiableList(new ArrayList<>()))).size(), b -> ((Set<?>) b.enter(Collections.unmodifiableSet(new LinkedHashSet<>()))).isEmpty(),
                b -> ((Collection<?>) b.enter(new java.util.concurrent.ConcurrentLinkedQueue<>())).size(), b -> ((Map<?, ?>) b.enter(new HashMap<>())).keySet().iterator(), b -> b.enter(new HashMap<>()).hashCode(),
                b -> ((Collection<?>) b.enter(new ArrayDeque<>())).iterator());
        for (Function<Boundary, Object> call : calls) {
            now[0] = 0;
            Boundary own = new Boundary(new Values(Meter.open(Limits.DEFAULT.withTime(java.time.Duration.ofNanos(10)), null, () -> now[0]), HOST_OBJECTS), 20);
            call.apply(own);
            now[0] = 11;
            MeterTest.assertOver(Limit.TIME, () -> call.apply(own));
        }
        List<Object> many = new ArrayList<>(Collections.nCopies(40_000, 1));
        int[] seen = {0};
        BoundaryTest.this.<Collection<Object>>in(new java.util.concurrent.ConcurrentLinkedQueue<>(many)).forEach(Made.consumer(e -> seen[0]++));
        assertThat(seen[0]).isEqualTo(40_000);
    }

    @Test
    void changesByTheHostAreNoticed() {
        List<Object>        arrayList  = new ArrayList<>(List.of(1, 2, 3));
        List<Object>        linkedList = new LinkedList<>(arrayList);
        Set<Object>         set        = new LinkedHashSet<>(arrayList);
        Map<Object, Object> map        = keys(arrayList.toArray());
        for (Collection<Object> host : List.of(arrayList, linkedList, set)) {
            Collection<Object> view = in(host);
            assertThatThrownBy(() -> {for (Object ignored : view) {host.add(host.size() + 5);}}).isInstanceOf(ConcurrentModificationException.class);
            assertThatThrownBy(() -> view.forEach(Made.consumer(e -> host.add(host.size() + 5)))).isInstanceOf(ConcurrentModificationException.class);
            assertThat(view.toArray()).isEqualTo(host.toArray());
        }
        Map<Object, Object> view = in(map);
        assertThatThrownBy(() -> view.forEach(Made.biConsumer((k, v) -> map.put(map.size() + 5, 1)))).isInstanceOf(ConcurrentModificationException.class);
        List<Object> part = ScriptMap.<List<Object>>cast(in(arrayList)).subList(0, 2);
        arrayList.add(1);
        assertThatThrownBy(part::size).isInstanceOf(ConcurrentModificationException.class);
    }

    @Test
    void collectionsWithAWrongSizeAreNoticed() {
        for (int size : new int[] {-1, 0, 2, 4}) {
            Set<Object> host = new LinkedHashSet<>(List.of(1, 2, 3)) {
                private static final long serialVersionUID = 1L;

                @Override
                public int size() {
                    return size;
                }
            };
            Set<Object>        view   = ScriptMap.cast(boundary(Limits.DEFAULT).enter(host));
            Collection<Object> values = ScriptMap.cast(boundary(Limits.DEFAULT).enter(Collections.unmodifiableCollection(host)));
            assertThatThrownBy(view::toArray).satisfiesAnyOf(e -> assertThat(e).isInstanceOf(ConcurrentModificationException.class), e -> assertThat(e).isInstanceOf(LimitReached.class));
            assertThatThrownBy(values::toArray).satisfiesAnyOf(e -> assertThat(e).isInstanceOf(ConcurrentModificationException.class), e -> assertThat(e).isInstanceOf(LimitReached.class));
        }
    }

    /** A class of the host can be slow, which no number of steps shows. */
    @Test
    void theClockIsReadForUnknownClasses() {
        long[]       now  = {0};
        List<Object> slow = new AbstractList<>() {
            @Override
            public Object get(int index) {
                now[0] += 100;
                return index;
            }

            @Override
            public int size() {
                return 1000;
            }
        };
        Boundary own  = new Boundary(new Values(Meter.open(Limits.DEFAULT.withTime(java.time.Duration.ofNanos(1000)), null, () -> now[0]), HOST_OBJECTS), 20);
        int[]    seen = {0};
        MeterTest.assertOver(Limit.TIME, () -> {for (Object ignored : (List<?>) own.enter(slow)) {seen[0]++;}});
        assertThat(seen[0]).isEqualTo(11);
    }

    @Test
    void aLinkedListIsNotGoneThroughAgainForEachElement() {
        List<Object> host = new LinkedList<>(Collections.nCopies(20_000, 1));
        for (Consumer<List<Object>> call : List.<Consumer<List<Object>>>of(l -> {for (Object ignored : l) {}}, List::hashCode, l -> l.indexOf(2), l -> l.lastIndexOf(2), List::toArray, l -> l.subList(100, 20_000).hashCode())) {
            Boundary own = boundary(Limits.DEFAULT);
            call.accept(ScriptMap.cast(own.enter(host)));
            assertThat(own.meter.steps()).isBetween(19_000L, 45_000L);
        }
        Boundary own = boundary(Limits.DEFAULT);
        List<?>  far = (List<?>) own.enter(host);
        far.get(10_000);
        assertThat(own.meter.steps()).isBetween(600L, 700L);
        MeterTest.assertOver(Limit.STEPS, () -> {for (int i = 0; i < 20_000; i++) {far.get(i % 2 == 0 ? 0 : 10_000);}});
    }

    // Out

    /** Each row of the table "Leaving" in the plan. */
    @Test
    void aViewForReadingLeavesByWhereItGoes() {
        List<Object>                 list   = new ArrayList<>(List.of(1, 2));
        NavigableMap<Object, Object> tree   = new TreeMap<>(Map.of(1, 2));
        Set<Object>                  set    = new LinkedHashSet<>(list);
        Deque<Object>                deque  = new ArrayDeque<>(list);
        for (Object host : List.of(list, tree, set, deque, new LinkedList<>(list), Map.of(1, 2))) {
            Object view = in(host);
            assertThat(boundary.result(view)).isSameAs(host);
            assertThat(((Object[]) boundary.result(new Object[] {view}))[0]).isSameAs(host);
            for (Object leaves : List.of(boundary.argument(view, Object.class), ((List<?>) boundary.argument(list(view), List.class)).get(0), ((Optional<?>) boundary.argument(Optional.of(view), Optional.class)).get())) {
                assertThat(leaves.getClass().getName()).startsWith(ReadOnly.class.getName() + "$");
            }
            for (Object leaves : List.of(boundary.store(view, Object.class), ((List<?>) boundary.store(list(view), List.class)).get(0), ((Optional<?>) boundary.store(Optional.of(view), Optional.class)).get())) {
                assertThat(leaves).isNotSameAs(host).isNotInstanceOf(ScriptValue.class);
                assertThat(leaves.toString()).isEqualTo(host.toString());
            }
        }
        assertThat(boundary.argument(in(list), List.class)).isEqualTo(list);
        assertThat(boundary.argument(in(tree), SortedMap.class)).isEqualTo(tree);
        assertThat(boundary.argument(in(tree), NavigableMap.class)).isEqualTo(tree);
        assertThat(boundary.argument(in(deque), Collection.class).getClass().getName()).startsWith(ReadOnly.class.getName() + "$");
        assertThat(boundary.argument(in(deque), Deque.class)).isInstanceOf(ArrayDeque.class);
        for (Class<?> type : List.of(Deque.class, java.util.Queue.class, LinkedList.class)) {
            assertThat(boundary.argument(in(new LinkedList<>(list)), type)).isInstanceOf(LinkedList.class).isEqualTo(list);
        }
        assertThat(boundary.argument(in(list), ArrayList.class)).isInstanceOf(ArrayList.class).isNotSameAs(list).isEqualTo(list);
        assertThat(boundary.argument(in(tree), TreeMap.class)).isInstanceOf(TreeMap.class).isNotSameAs(tree).isEqualTo(tree);
        class OrderLines extends ArrayList<Object> {
            private static final long serialVersionUID = 1L;
        }
        assertThatThrownBy(() -> boundary.argument(in(new OrderLines()), OrderLines.class)).isInstanceOf(SecurityException.class).hasMessageContaining("wants a").hasMessageContaining("OrderLines");
    }

    /** What a script may only read cannot be made changeable by sending it out and reading it again, nor by a part of it. */
    @Test
    void nothingThatLeavesIsTheCollectionItself() {
        List<Object>        list = new ArrayList<>(List.of(1, 2));
        Map<Object, Object> map  = keys(new Object[] {1, 2});
        List<Object>        view = in(list);
        Map<Object, Object> maps = in(map);
        Collection<Object>  part = ScriptMap.cast(map.entrySet());
        for (Object sent : List.of(view.subList(0, 1), maps.keySet(), maps.values(), maps.entrySet(), maps.entrySet().iterator().next())) {
            for (Object leaves : List.of(boundary.result(sent), boundary.argument(sent, Object.class), boundary.store(sent, Object.class))) {
                assertThat(leaves).isNotInstanceOf(ScriptValue.class);
                if (leaves instanceof Collection<?> collection) {ValuesTest.outcome(() -> {
                    collection.clear();
                    return null;
                });}
                if (leaves instanceof Map.Entry<?, ?> entry) {assertThatThrownBy(() -> entry.setValue(null)).isInstanceOf(UnsupportedOperationException.class);}
            }
        }
        assertThat(list).hasSize(2);
        assertThat(map).hasToString("{1=1, 2=2}");
        assertThat(part).hasSize(2);
    }

    @Test
    void collectionsOfTheScriptLeaveAsCopies() {
        Values                        own  = boundary.values;
        ScriptHashMap<Object, Object> map  = new ScriptHashMap<>(own);
        ScriptTreeMap<Object, Object> tree = new ScriptTreeMap<>(own, null);
        ScriptTreeMap<Object, Object> down = new ScriptTreeMap<>(own, Made.comparator((a, b) -> ((Integer) b).compareTo((Integer) a)));
        ScriptHashSet<Object>         set  = new ScriptHashSet<>(own);
        ScriptDeque<Object>           deque = new ScriptDeque<>(own);
        for (int i = 0; i < 3; i++) {
            map.put(9 - i, list(i));
            tree.put(9 - i, i);
            down.put(i, i);
            set.add(9 - i);
            deque.add(i);
        }
        Map<Object, Class<?>> expected = new java.util.IdentityHashMap<>();
        expected.put(list(1, null), ArrayList.class);
        expected.put(new ArrayView<>(own, new Object[] {1}), ArrayList.class);
        expected.put(new FixedList<>(own, new Object[] {1, null}, false), Collections.unmodifiableList(new ArrayList<>()).getClass());
        expected.put(map, LinkedHashMap.class);
        expected.put(tree, TreeMap.class);
        expected.put(down, LinkedHashMap.class);
        expected.put(new FixedMap<>(own, new Object[] {1, 2}, true, true), Collections.unmodifiableMap(new HashMap<>()).getClass());
        expected.put(set, LinkedHashSet.class);
        expected.put(new KeySet.Fixed<>(own, new Object[] {1}, true, true), Collections.unmodifiableSet(new LinkedHashSet<>()).getClass());
        expected.put(deque, ArrayDeque.class);
        expected.put(map.values(), ArrayList.class);
        expected.put(map.keySet(), LinkedHashSet.class);
        expected.put(map.entrySet(), LinkedHashSet.class);
        expected.put(new Object[] {list(1)}, Object[].class);
        expected.put(new int[] {1}, int[].class);
        expected.forEach((object, type) -> {
            for (Object copy : List.of(boundary.result(object), boundary.argument(object, Object.class), boundary.store(object, Object.class))) {
                assertThat(copy).isExactlyInstanceOf(type).isNotSameAs(object);
                if (object instanceof ScriptValue) {assertThat(copy.toString()).isEqualTo(object.toString());}
                assertNoneOfTheScript(copy);
            }
        });
    }

    private static void assertNoneOfTheScript(Object object) {
        if (object == null) {return;}
        assertThat(object).isNotInstanceOf(ScriptValue.class);
        if (object instanceof Collection<?> collection) {collection.forEach(Made.consumer(BoundaryTest::assertNoneOfTheScript));}
        if (object instanceof Object[] array) {Arrays.asList(array).forEach(Made.consumer(BoundaryTest::assertNoneOfTheScript));}
        if (object instanceof Map<?, ?> map) {
            assertNoneOfTheScript(map.keySet().toArray());
            assertNoneOfTheScript(map.values().toArray());
        }
    }

    @Test
    void codeOfTheScriptDoesNotLeave() {
        Runnable lambda = () -> {};
        for (Object object : List.of(lambda, list(lambda), Optional.of(lambda), new Object[] {lambda}, new ScriptEntry.Fixed<>(boundary.values, 1, lambda))) {
            assertThatThrownBy(() -> boundary.result(object)).isInstanceOf(SecurityException.class);
            assertThatThrownBy(() -> boundary.argument(object, Object.class)).isInstanceOf(SecurityException.class);
            Map<Object, Object> kept = new TreeMap<>(java.util.Comparator.comparing(Object::toString));
            kept.put("a", 1);
            Map<Object, Object> view = in(kept);
            Object              got  = ValuesTest.outcome(() -> view.get(object));
            if (object instanceof Map.Entry) {
                assertThat(got).isNull(); // compared by us, not by the host
            } else {
                assertThat(got).isEqualTo(SecurityException.class);
            }
        }
        Line line = new Line();
        assertThat(boundary.result(list(line))).isEqualTo(List.of(line));
    }

    /** Otherwise the copy would lose an entry in silence. */
    @Test
    void keysThatHaveBecomeEqualAreRefused() {
        ScriptHashMap<Object, Object> map   = new ScriptHashMap<>(boundary.values);
        ScriptHashSet<Object>         set   = new ScriptHashSet<>(boundary.values);
        ScriptArrayList<Object>       first = list(1);
        map.put(first, "first");
        map.put(list(1, 2), "second");
        set.add(first);
        set.add(list(1, 2));
        first.add(2);

        assertThatThrownBy(() -> boundary.result(map)).isInstanceOf(IllegalStateException.class).hasMessageContaining("are equal by now");
        assertThatThrownBy(() -> boundary.result(set)).isInstanceOf(IllegalStateException.class).hasMessageContaining("are equal by now");
        Values  granted = boundary.values;
        ScriptTreeMap<Object, Object> never = new ScriptTreeMap<>(granted, Made.comparator((a, b) -> -1));
        never.put("a", 1);
        never.put("a", 2);
        assertThatThrownBy(() -> boundary.result(never)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void leavingIsLimited() {
        Object shared = "x";
        Boundary own  = boundary(Limits.DEFAULT);
        for (int i = 0; i < 19; i++) {shared = new FixedList<>(own.values, new Object[] {shared, shared, shared}, true);}
        Object last = shared;
        assertThatThrownBy(() -> own.result(last)).isInstanceOf(LimitReached.class);
        ScriptArrayList<Object> itself = list();
        itself.add(itself);
        MeterTest.assertOver(Limit.DEPTH, () -> boundary.result(itself));

        // keys with one hash, which a comparator has sorted, so that nothing was hashed
        Boundary                      sorted = boundary(Limits.DEFAULT);
        ScriptTreeMap<Object, Object> map    = new ScriptTreeMap<>(sorted.values, Made.comparator((a, b) -> sorted.values.compare(a, b)));
        for (int i = 0; i < 4096; i++) {
            StringBuilder key = new StringBuilder();
            for (int bit = 0; bit < 12; bit++) {key.append((i >> bit & 1) == 0 ? "Aa" : "BB");}
            map.put(key.toString(), i);
        }
        MeterTest.assertOver(Limit.STEPS, () -> sorted.result(map));

        List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        Boundary third = boundary(Limits.DEFAULT);
        assertThat(third.result(third.enter(cyclic))).isSameAs(cyclic);
        MeterTest.assertOver(Limit.DEPTH, () -> third.store(third.enter(cyclic), Object.class));
        MeterTest.assertOver(Limit.DEPTH, () -> {
            Boundary fourth = boundary(Limits.DEFAULT);
            fourth.enter(cyclic).hashCode();
        });
        MeterTest.assertOver(Limit.MEMORY, () -> {
            Boundary fifth = boundary(Limits.DEFAULT.withSteps(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(1)));
            while (true) {fifth.enter(new ArrayList<>());}
        });
    }

    /** A map of the host is copied with its own keys, whose equals may have no grant, and with its own order. */
    @Test
    void mapsOfTheHostAreCopiedByTheJdk() {
        Map<Object, Object> keys = new HashMap<>(Map.of(new Key(1), 1, new Key(2), 2));
        assertThat(boundary.store(in(keys), Map.class)).isEqualTo(keys).isNotSameAs(keys);
        assertThat(boundary.store(BoundaryTest.this.<Map<Object, Object>>in(keys).keySet(), Set.class)).isEqualTo(keys.keySet());
        assertThat(boundary.result(BoundaryTest.this.<Map<Object, Object>>in(keys).entrySet())).isEqualTo(keys.entrySet());
        TreeMap<String, Object> ignoresCase = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ignoresCase.put("a", 1);
        assertThat(ScriptMap.<Map<Object, Object>>cast(boundary.store(in(ignoresCase), Map.class)).get("A")).isEqualTo(1);
        assertThat(boundary.store(in(new TreeSet<>(ignoresCase.keySet())), Set.class)).isInstanceOf(TreeSet.class);
    }

    @Test
    void afterItsEvaluationAViewIsOfNoUse() {
        List<Object>        list = in(new ArrayList<>(List.of(1)));
        Map<Object, Object> map  = in(new HashMap<>(Map.of(1, 1)));
        Deque<Object>       deque = in(new ArrayDeque<>(List.of(1)));
        Iterator<Object>    all  = list.iterator();
        boundary.meter.close();
        for (Runnable use : List.<Runnable>of(list::size, () -> list.get(0), list::hashCode, all::next, () -> map.get(1), map::keySet, deque::peek, deque::iterator)) {
            assertThatThrownBy(use::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("has ended");
        }
    }
}
