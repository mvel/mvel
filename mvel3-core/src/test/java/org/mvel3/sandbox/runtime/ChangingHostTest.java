package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Collections of the host that a script may change. {@link ListsLikeJavaTest} and {@link MapsLikeJavaTest} compare them with the JDK. */
@Timeout(60)
class ChangingHostTest {

    private final Boundary boundary = boundary(Limits.DEFAULT);

    private static Boundary boundary(Limits limits) {
        return new Boundary(new Values(Meter.open(limits), BoundaryTest.HOST_OBJECTS), 20);
    }

    @SuppressWarnings("unchecked")
    private <T> T change(Object host) {
        return (T) boundary.enterToChange(host);
    }

    @SuppressWarnings("unchecked")
    private <T> T read(Object host) {
        return (T) boundary.enter(host);
    }

    private ScriptArrayList<Object> list(Object... elements) {
        return list(boundary, elements);
    }

    private static ScriptArrayList<Object> list(Boundary boundary, Object... elements) {
        return new ScriptArrayList<>(boundary.values, elements.clone(), elements.length);
    }

    /** What is in a list stays the same object if it is only moved, and what the script puts in is a copy. */
    @Test
    void elementsKeepTheirIdentity() {
        List<Object> one   = new ArrayList<>(List.of(1));
        List<Object> two   = new ArrayList<>(List.of(2));
        String[]     array = {"a"};
        for (List<Object> host : List.<List<Object>>of(new ArrayList<>(), new LinkedList<>(), new CopyOnWriteArrayList<>())) {
            host.addAll(List.of(two, one, array));
            List<Object> view = change(host);
            view.sort(Made.comparator((a, b) -> a instanceof List<?> l && b instanceof List<?> r ? (Integer) l.get(0) - (Integer) r.get(0) : 0));
            view.replaceAll(Made.operator(e -> e instanceof Object[] ? "a" : e));
            view.removeIf(Made.predicate(e -> false));
            view.set(0, view.get(0));
            view.add(5);
            view.removeIf(Made.predicate(e -> e.equals(5)));

            assertThat(host).hasSize(3);
            assertThat(host.get(0)).isSameAs(one);
            assertThat(host.get(1)).isSameAs(two);
        }
        Map<Object, Object> map = new HashMap<>(Map.of("a", one));
        this.<Map<Object, Object>>change(map).replaceAll(Made.biFunction((k, v) -> v));
        this.<Map<Object, Object>>change(map).compute("a", Made.biFunction((k, v) -> v));
        assertThat(map.get("a")).isSameAs(one);

        ScriptArrayList<Object> own  = list(1);
        List<Object>            host = new ArrayList<>();
        this.<List<Object>>change(host).add(own);
        own.add(2);
        assertThat(host).isEqualTo(List.of(List.of(1)));
        assertThat(host.get(0)).isExactlyInstanceOf(ArrayList.class);
    }

    @Test
    void whatIsInsideIsStillForReading() {
        List<Object>        inner = new ArrayList<>(List.of(1));
        List<Object>        list  = change(new ArrayList<>(List.of(inner)));
        Map<Object, Object> map   = change(new HashMap<>(Map.of("k", inner)));
        for (Object reached : List.of(list.get(0), list.iterator().next(), list.subList(0, 1).get(0), list.remove(0), map.get("k"), map.values().iterator().next(), map.put("k", 1))) {
            assertThatThrownBy(() -> ScriptMap.<List<Object>>cast(reached).add(1)).isInstanceOf(UnsupportedOperationException.class);
        }
        assertThat(inner).hasSize(1);
        assertThat((Object) read(inner)).isSameAs(read(inner));
        assertThat((Object) change(inner)).isSameAs(change(inner)).isNotSameAs(read(inner));
    }

    /** In Java this adds to the list in the map. Here the map has a copy, so it must not look as if it worked. */
    @Test
    void whatComputeIfAbsentGivesIsWhatIsInTheMap() {
        Map<Object, Object> host = new HashMap<>();
        Map<Object, Object> view = change(host);
        List<Object>        got  = ScriptMap.cast(view.computeIfAbsent("k", Made.function(k -> list(1))));

        assertThat(host).hasToString("{k=[1]}");
        assertThatThrownBy(() -> got.add(2)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(view.get("k")).isSameAs(got);
    }

    enum Size {
        SMALL, LARGE {}
    }

    @Test
    void mapsAndSetsWithSimpleKeysCanBeChanged() {
        for (Object[] keys : new Object[][] {{"a", "b"}, {1, 2}, {1L, 2L}, {new UUID(1, 1), new UUID(1, 2)}, {Size.SMALL, Size.LARGE}}) {
            for (Map<Object, Object> host : List.<Map<Object, Object>>of(new HashMap<>(), new LinkedHashMap<>(), new ConcurrentHashMap<>(), new TreeMap<>())) {
                Map<Object, Object> view = change(host);
                view.put(keys[0], 1);
                view.put(keys[1], 2);
                view.merge(keys[1], 5, Made.biFunction((a, b) -> (Integer) a + (Integer) b));
                view.entrySet().forEach(Made.consumer(e -> {if (e.getKey().equals(keys[0])) {e.setValue(9);}}));
                assertThat(host.get(keys[0])).isEqualTo(9);
                view.remove(keys[0]);
                assertThat(host).isEqualTo(Map.of(keys[1], 7));
                view.keySet().removeIf(Made.predicate(k -> true));
                assertThat(host).isEmpty();
            }
            for (Set<Object> host : List.<Set<Object>>of(new HashSet<>(), new LinkedHashSet<>(), new TreeSet<>())) {
                Set<Object> view = change(host);
                assertThat(view.add(keys[0])).isTrue();
                assertThat(view.add(keys[0])).isFalse();
                assertThat(view.addAll(list(keys))).isTrue();
                assertThat(view.addAll(list(keys))).isFalse();
                assertThat(view.retainAll(list(keys[1]))).isTrue();
                assertThat(host).isEqualTo(Set.of(keys[1]));
                view.clear();
                assertThat(host).isEmpty();
            }
        }
    }

    /** Decision 2 of the plan. A map with other keys can get very slow, and stays so. */
    @Test
    void otherMapsAndKeysAreRefused() {
        Map<Object, Object> texts = new HashMap<>(Map.of("a", 1));
        Map<Object, Object> view  = change(texts);
        for (Consumer<Map<Object, Object>> change : List.<Consumer<Map<Object, Object>>>of(m -> m.put(1L, 1), m -> m.put(null, 1), m -> m.put(1.0, 1), m -> m.put(list(1), 1), m -> m.put('a', 1), m -> m.computeIfAbsent(1, Made.function(k -> 1)),
                                                                                           m -> m.merge(1, 1, Made.biFunction((a, b) -> 1)), m -> m.putAll(new FixedMap<>(boundary.values, new Object[] {"b", 1, 2L, 1}, true, true)))) {
            assertThatThrownBy(() -> change.accept(view)).isInstanceOf(SecurityException.class).hasMessageContaining("cannot change this map or set").hasMessageContaining("Grant a method");
        }
        assertThat(texts).isEqualTo(Map.of("a", 1));

        Map<Object, Object> empty = new HashMap<>();
        assertThatThrownBy(() -> this.<Map<Object, Object>>change(empty).putAll(new FixedMap<>(boundary.values, new Object[] {"b", 1, 2L, 1}, true, true))).hasMessageContaining("of one class");
        this.<Map<Object, Object>>change(empty).put(1L, 1);
        assertThat(empty).hasSize(1);

        Map<Object, Object> mixed = new HashMap<>(Map.of("a", 1, 2L, 2));
        Map<Object, Object> dates = new HashMap<>(Map.of(java.time.LocalDate.EPOCH, 1));
        Map<Object, Object> own   = new HashMap<>() {
            private static final long serialVersionUID = 1L;
        };
        own.put("a", 1);
        Map<Object, Object> sorted = new TreeMap<>(Collections.reverseOrder());
        sorted.put("a", 1);
        for (Map<Object, Object> host : List.<Map<Object, Object>>of(mixed, dates, own, sorted, new Hashtable<>(Map.of("a", 1)), Collections.unmodifiableMap(texts), new java.util.WeakHashMap<>(Map.of("a", 1)))) {
            Map<Object, Object> other = change(host);
            Map<Object, Object> old   = new HashMap<>(host);
            Object              key   = host.keySet().iterator().next();
            for (Consumer<Map<Object, Object>> change : List.<Consumer<Map<Object, Object>>>of(m -> m.put(key, 5), m -> m.put("new", 5), m -> m.remove(key), m -> m.replaceAll(Made.biFunction((k, v) -> 7)), m -> m.keySet().removeIf(Made.predicate(k -> true)),
                                                                                               m -> m.entrySet().iterator().next().setValue(6), m -> {
                Iterator<?> all = m.keySet().iterator();
                all.next();
                all.remove();
            })) {
                assertThatThrownBy(() -> change.accept(other)).as(host.getClass().getName()).isInstanceOf(SecurityException.class);
            }
            assertThat(host).isEqualTo(old);
            assertThat(other.get(key)).isEqualTo(old.get(key));
        }
        assertThatThrownBy(() -> change(new ArrayDeque<>())).isInstanceOf(SecurityException.class).hasMessageContaining("can only change a List, Set or Map");
    }

    /** The host, or another evaluation, can change the map in between. */
    @Test
    void theKeysAreLookedAtAgainIfTheHostChangesThem() {
        Map<Object, Object> host = new HashMap<>();
        Map<Object, Object> view = change(host);
        view.put("a", 1);
        host.put(5L, 1);
        assertThatThrownBy(() -> view.put("b", 1)).isInstanceOf(SecurityException.class);
        host.clear();
        view.put(7, 1);
        Boundary            inner = new Boundary(new Values(Meter.open(Limits.DEFAULT, boundary.meter), BoundaryTest.HOST_OBJECTS), 20);
        Map<Object, Object> other = ScriptMap.cast(inner.enterToChange(host));
        assertThatThrownBy(() -> other.put("a", 1)).isInstanceOf(SecurityException.class);
        other.put(8, 1);
        view.put(9, 1);
        assertThat(host.keySet()).isEqualTo(Set.of(7, 8, 9));
    }

    @Test
    void aListInUseCannotBeChanged() {
        List<Consumer<List<Object>>> changes = List.of(l -> l.add(1), l -> l.set(0, 1), l -> l.remove(0), List::clear, l -> l.sort(null), l -> l.replaceAll(Made.operator(e -> 1)), l -> l.removeIf(Made.predicate(e -> true)), l -> l.subList(0, 1).clear());
        for (List<Object> host : List.of(new ArrayList<Object>(List.of(3, 2, 1)), new LinkedList<Object>(List.of(3, 2, 1)))) {
            List<Object> view    = change(host);
            List<Object> reading = read(host);
            for (Consumer<List<Object>> change : changes) {
                Runnable now = () -> change.accept(view);
                assertInUse(() -> view.removeIf(Made.predicate(e -> run(now))));
                assertInUse(() -> view.replaceAll(Made.operator(e -> run(now))));
                assertInUse(() -> view.sort(Made.comparator((a, b) -> run(now) ? 1 : 0)));
                assertInUse(() -> view.subList(0, 2).removeIf(Made.predicate(e -> run(now))));
                assertInUse(() -> view.subList(0, 2).sort(Made.comparator((a, b) -> run(now) ? 1 : 0)));
                assertInUse(() -> view.removeIf(Made.predicate(e -> run(() -> change.accept(view.subList(0, 2))))));
                ((HostList<Object>) reading).lock(); // as when one of its methods runs an equals of the script
                assertInUse(now);
                ((HostList<Object>) reading).unlock();
            }
            assertThat(host).containsExactly(3, 2, 1);
            view.add(0);
            assertThat(host).containsExactly(3, 2, 1, 0);
        }
        Map<Object, Object> host = new LinkedHashMap<>(Map.of("a", 1));
        Map<Object, Object> view = change(host);
        for (Consumer<Map<Object, Object>> change : List.<Consumer<Map<Object, Object>>>of(m -> m.put("a", 2), m -> m.put("b", 2), m -> m.remove("a"), Map::clear, m -> m.replaceAll(Made.biFunction((k, v) -> 3)), m -> m.keySet().clear())) {
            assertInUse(() -> view.computeIfAbsent("c", Made.function(k -> run(() -> change.accept(view)))));
            assertInUse(() -> view.replaceAll(Made.biFunction((k, v) -> run(() -> change.accept(view)))));
            assertInUse(() -> view.values().removeIf(Made.predicate(v -> run(() -> change.accept(view)))));
        }
        assertThat(host).hasToString("{a=1}");
        view.put("b", 2);
        assertThat(host).hasSize(2);
    }

    private static boolean run(Runnable code) {
        code.run();
        return true;
    }

    private static void assertInUse(Runnable code) {
        assertThatThrownBy(code::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("while one of its methods goes through it");
    }

    /** A function can call a member of the host that changes the same collection. */
    @Test
    void changesByTheHostInBetweenAreNoticed() {
        List<Object> list = new ArrayList<>(List.of(1, 2, 3));
        List<Object> view = change(list);
        for (Runnable code : List.<Runnable>of(() -> view.removeIf(Made.predicate(e -> list.add(9))), () -> view.replaceAll(Made.operator(e -> list.add(9))), () -> view.sort(Made.comparator((a, b) -> {
            list.add(9);
            return -1;
        })))) {
            assertThatThrownBy(code::run).isInstanceOf(ConcurrentModificationException.class);
            assertThat(list.subList(0, 3)).containsExactly(1, 2, 3);
            list.subList(3, list.size()).clear();
        }
        Map<Object, Object> map     = new HashMap<>(Map.of("a", 1));
        Map<Object, Object> mapView = change(map);
        assertThatThrownBy(() -> mapView.computeIfAbsent("b", Made.function(k -> map.put("c", 2) == null))).isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> mapView.compute("a", Made.biFunction((k, v) -> map.remove("a")))).isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> mapView.keySet().removeIf(Made.predicate(k -> map.put("d", 1) == null))).isInstanceOf(ConcurrentModificationException.class);
        assertThat(map.keySet()).isEqualTo(Set.of("c", "d"));
    }

    /** At whatever step or byte the limit comes, the host's collection is as before a call or as after it. */
    @Test
    void theLimitComesBetweenChanges() {
        List<Consumer<List<Object>>> lists = List.of(l -> l.add(9), l -> l.sort(null), l -> l.removeIf(Made.predicate(e -> e.equals(3))), l -> l.replaceAll(Made.operator(e -> (Integer) e + 1)), l -> l.subList(1, 3).clear(), l -> l.remove((Object) 5), l -> l.set(0, 7),
                                                     l -> l.add(1, 8), l -> l.addAll(1, l), List::clear);
        List<Consumer<Map<Object, Object>>> maps = List.of(m -> m.put("x", 1), m -> m.putAll(m), m -> m.replaceAll(Made.biFunction((k, v) -> 2)), m -> m.keySet().removeIf(Made.predicate(k -> k.equals("b") || k.equals("c"))), m -> m.computeIfAbsent("n", Made.function(k -> 5)),
                                                           m -> m.merge("n", 2, Made.biFunction((a, b) -> (Integer) a + (Integer) b)), m -> m.values().remove(7), m -> m.entrySet().iterator().next().setValue(4), Map::clear);
        checkLimits(lists, () -> new ArrayList<>(List.of(5, 3, 4, 3, 2, 1)));
        checkLimits(lists, () -> new LinkedList<>(List.of(5, 3, 4, 3, 2, 1)));
        checkLimits(maps, () -> new LinkedHashMap<>(new TreeMap<>(Map.of("a", 1, "b", 2, "c", 3, "d", 4))));
        checkLimits(maps, () -> new TreeMap<>(Map.of("a", 1, "b", 2, "c", 3, "d", 4)));
    }

    private static <T> void checkLimits(List<Consumer<T>> script, java.util.function.Supplier<T> make) {
        T            java   = make.get();
        List<String> states = new ArrayList<>(List.of(java.toString()));
        for (Consumer<T> call : script) {
            call.accept(java);
            states.add(java.toString());
        }
        for (boolean isMemory : new boolean[] {false, true}) {
            for (int limit = 1; ; limit++) {
                T   host = make.get();
                int done = 0;
                try {
                    Boundary own  = boundary(isMemory ? Limits.DEFAULT.withAllocatedBytes(8L * limit) : Limits.DEFAULT.withSteps(limit));
                    T        view = ScriptMap.cast(own.enterToChange(host));
                    for (Consumer<T> call : script) {
                        call.accept(view);
                        done++;
                    }
                    assertThat(host.toString()).isEqualTo(states.get(done));
                    assertThat(limit).isGreaterThan(50);
                    break;
                } catch (LimitReached e) {
                    assertThat(host.toString()).as("limit " + limit).isEqualTo(states.get(done));
                }
            }
        }
    }

    @Test
    void whatTheHostRefusesIsPassedOnAndChangesNothing() {
        for (List<Object> host : List.of(List.<Object>of(1, 2), Collections.unmodifiableList(new ArrayList<Object>(List.of(1, 2))), Arrays.<Object>asList(1, 2))) {
            assertThatThrownBy(() -> this.<List<Object>>change(host).add(3)).isInstanceOf(UnsupportedOperationException.class);
            assertThat(host).containsExactly(1, 2);
        }
        Map<Object, Object> host = new ConcurrentHashMap<>(Map.of("a", 1));
        assertThatThrownBy(() -> this.<Map<Object, Object>>change(host).putAll(new FixedMap<>(boundary.values, new Object[] {"b", 1, "c", null}, false, true))).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> this.<Map<Object, Object>>change(host).replaceAll(Made.biFunction((k, v) -> null))).isInstanceOf(NullPointerException.class);
        assertThat(host).isEqualTo(Map.of("a", 1));
    }

    @Test
    void codeOfTheScriptCannotBePutIn() {
        Runnable     lambda = () -> {};
        List<Object> host   = new ArrayList<>(List.of(1));
        Map<Object, Object> map = new HashMap<>(Map.of("a", 1));
        for (Object object : List.of(lambda, list(lambda), Optional.of(lambda))) {
            for (Runnable code : List.<Runnable>of(() -> this.<List<Object>>change(host).add(object), () -> this.<List<Object>>change(host).set(0, object), () -> this.<List<Object>>change(host).addAll(list(1, object)),
                                                   () -> this.<List<Object>>change(host).replaceAll(Made.operator(e -> object)), () -> this.<Map<Object, Object>>change(map).put("b", object),
                                                   () -> this.<Map<Object, Object>>change(map).replaceAll(Made.biFunction((k, v) -> object)))) {
                assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
            }
        }
        assertThat(host).containsExactly(1);
        assertThat(map).isEqualTo(Map.of("a", 1));
    }

    @Test
    void aLinkedListCanBeChangedAsADeque() {
        LinkedList<Object> host = new LinkedList<>();
        Deque<Object>      java = new LinkedList<>();
        Deque<Object>      view = change(host);
        for (Consumer<Deque<Object>> call : List.<Consumer<Deque<Object>>>of(d -> d.addFirst(1), d -> d.addLast(2), d -> d.offer(3), d -> d.offerFirst(3), d -> d.offerLast(1), d -> d.push(4), d -> d.removeLastOccurrence(3), Deque::pop, Deque::poll,
                                                                             d -> d.removeFirstOccurrence(2), Deque::pollLast, Deque::pollFirst, Deque::pollFirst)) {
            call.accept(view);
            call.accept(java);
            assertThat(host).isEqualTo(java);
        }
        view.add(1);
        assertThat(view.getFirst()).isEqualTo(1);
        assertThat(view.removeLast()).isEqualTo(1);
        for (Consumer<Deque<Object>> call : List.<Consumer<Deque<Object>>>of(Deque::remove, Deque::removeFirst, Deque::removeLast, Deque::pop)) {
            assertThatThrownBy(() -> call.accept(view)).isInstanceOf(java.util.NoSuchElementException.class);
        }
        assertThat(view.pollLast()).isNull();
    }

    @Test
    void aViewForChangingLeavesAsTheCollectionItself() {
        List<Object>        list = new ArrayList<>(List.of(1, 2));
        Map<Object, Object> map  = new HashMap<>(Map.of("a", 1));
        for (Object host : List.of(list, map)) {
            assertThat(boundary.result(change(host))).isSameAs(host);
            assertThat(boundary.argument(change(host), Object.class)).isSameAs(host);
            assertThat(boundary.store(change(host), Object.class)).isSameAs(host);
        }
        Object part = this.<List<Object>>change(list).subList(0, 1);
        assertThat(boundary.result(part)).isExactlyInstanceOf(ArrayList.class).isEqualTo(List.of(1));
        assertThat(boundary.argument(part, Object.class)).isExactlyInstanceOf(ArrayList.class);
    }

    /** The case that the review of step 7 found: a member of the host puts what it gets somewhere that the script may change. */
    @Test
    void whatCameInForReadingCannotBeChangedByWayOfTheHost() {
        List<Object>        inner  = new ArrayList<>(List.of(1));
        Map<Object, Object> byName = new HashMap<>(Map.of("a", inner));
        List<List<Object>>  hosts  = List.of(new ArrayList<>(List.of(inner)), new LinkedList<>(List.of(inner)), new ArrayList<>(List.of(byName)), new ArrayList<>(List.of(Optional.of(inner))),
                                             new ArrayList<>(List.of(Map.entry(1, inner))), new ArrayList<>(List.<Object>of(new Object[] {inner})), new ArrayList<>(List.of(new LinkedHashSet<>(List.of(inner)))), new ArrayList<>(List.of(byName.values())));
        for (List<Object> matrix : hosts) {
            List<Object> registry = new ArrayList<>((Collection<?>) boundary.argument(read(matrix), Collection.class));
            Object       reached  = registry.get(0);
            if (reached instanceof Map<?, ?> map) {reached = map.values();}
            if (reached instanceof Optional<?> optional) {reached = optional.get();}
            if (reached instanceof Map.Entry<?, ?> entry) {reached = entry.getValue();}
            if (reached instanceof Object[] array) {reached = array[0];}
            if (((Collection<?>) reached).iterator().next() instanceof Collection<?> deeper) {reached = deeper;}
            Collection<Object> got = ScriptMap.cast(reached);
            assertThat(got.toString()).isEqualTo("[1]");
            assertThatThrownBy(() -> got.add(2)).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(got::clear).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> got.remove(1)).isInstanceOf(UnsupportedOperationException.class);
            if (got instanceof List<Object> list) {assertThatThrownBy(() -> this.<List<Object>>change(list).set(0, 2)).isInstanceOf(UnsupportedOperationException.class);}
        }
        assertThat(inner).containsExactly(1);
    }

    @Test
    void viewsForTheHostReadLikeTheCollection() {
        Map<Object, Object> ignoresCase = new TreeMap<>(ScriptMap.<java.util.Comparator<Object>>cast(String.CASE_INSENSITIVE_ORDER));
        ignoresCase.put("a", new ArrayList<>(List.of(1)));
        ignoresCase.put("b", null);
        for (Object host : List.of(new ArrayList<>(Arrays.asList(1, null, List.of(2))), new LinkedList<>(List.of(1, 2, 3)), new LinkedHashSet<>(List.of(1, List.of(2))), ignoresCase, new HashMap<>(Map.of("k", Map.of(1, List.of(2)))))) {
            Object view = boundary.argument(read(host), Object.class);
            assertThat(view).isNotSameAs(host).isEqualTo(host).hasToString(host.toString());
            assertThat(host).isEqualTo(view);
            assertThat(view.hashCode()).isEqualTo(host.hashCode());
            assertThat(boundary.argument(read(view), Object.class)).isSameAs(view);
        }
        Map<Object, Object> view = ScriptMap.cast(boundary.argument(read(ignoresCase), Map.class));
        assertThat(view.get("A")).isEqualTo(List.of(1));
        assertThat(view.containsKey("B")).isTrue();
        boundary.meter.close();
        assertThat(view).hasSize(2); // the host can keep it
    }

    @Test
    void workOnTheHostIsCharged() {
        List<Object> list = new ArrayList<>(Collections.nCopies(100_000, 1));
        MeterTest.assertOver(Limit.STEPS, () -> {while (true) {ScriptMap.<List<Object>>cast(boundary.enterToChange(list)).add(0, 1);}});
        assertThat(list.size()).isLessThan(101_000);
        Map<Object, Object> map = new HashMap<>();
        MeterTest.assertOver(Limit.STEPS, () -> {
            Map<Object, Object> view = ScriptMap.cast(boundary(Limits.DEFAULT).enterToChange(map));
            for (int i = 0; ; i++) {view.put(i, i);}
        });
        assertThat(map.size()).isBetween(50_000, 200_000);
        Boundary own = boundary(Limits.DEFAULT.withAllocatedBytes(1 << 20).withSteps(Long.MAX_VALUE));
        MeterTest.assertOver(Limit.MEMORY, () -> {while (true) {ScriptMap.<List<Object>>cast(own.enterToChange(list)).add(1);}});
    }

    // From the review of step 8

    /** Since Java 21, {@code reversed()} gives a list whose {@code removeIf} goes from the end to the start. Any class of the host can do so. */
    @Test
    void listsThatGoAnotherWayAreChangedRightly() {
        for (List<Object> base : List.<List<Object>>of(new ArrayList<>(), new LinkedList<>(), new CopyOnWriteArrayList<>(), new Backwards(), new java.util.Vector<>(), Collections.synchronizedList(new LinkedList<>()))) {
            for (boolean isReversed : new boolean[] {false, true}) {
                base.clear();
                base.addAll(List.of(5, 1, 4, 2, 3));
                List<Object> host = base;
                if (isReversed) {
                    try {
                        host = ScriptMap.cast(List.class.getMethod("reversed").invoke(base));
                    } catch (ReflectiveOperationException e) {
                        continue; // before Java 21
                    }
                }
                List<Object> java = new ArrayList<>(host);
                List<Object> view = change(host);
                for (Consumer<List<Object>> call : List.<Consumer<List<Object>>>of(l -> l.removeIf(Made.predicate(e -> e.equals(4))), l -> l.replaceAll(Made.operator(e -> (Integer) e * 2)), l -> l.sort(null), l -> l.add(9), l -> l.removeIf(Made.predicate(e -> (Integer) e < 5)),
                                                                                   l -> l.addAll(1, l.subList(0, 2)), l -> l.subList(1, 4).sort(Made.comparator(Collections.reverseOrder())), l -> l.subList(1, 4).removeIf(Made.predicate(e -> e.equals(9))), l -> l.removeIf(Made.predicate(e -> true)))) {
                    call.accept(view);
                    call.accept(java);
                    assertThat(new ArrayList<>(host)).as(host.getClass().getName()).isEqualTo(java);
                }
            }
        }
    }

    private static final class Backwards extends ArrayList<Object> {
        private static final long serialVersionUID = 1L;

        /** Also asks twice. */
        @Override
        public boolean removeIf(java.util.function.Predicate<? super Object> filter) {
            boolean isAny = false;
            for (int i = size() - 1; i >= 0; i--) {isAny |= filter.test(get(i));}
            for (int i = size() - 1; i >= 0; i--) {
                if (filter.test(get(i))) {remove(i);}
            }
            return isAny;
        }

        @Override
        public void replaceAll(java.util.function.UnaryOperator<Object> operator) {
            for (int i = size() - 1; i >= 0; i--) {set(i, operator.apply(get(i)));}
        }
    }

    /** The size does not show such a change. */
    @Test
    void changesByTheHostThatKeepTheSizeAreNoticed() {
        for (List<Object> list : List.<List<Object>>of(new ArrayList<>(), new LinkedList<>(), new java.util.Vector<>())) {
            List<Object> view = change(list);
            for (Runnable code : List.<Runnable>of(() -> view.removeIf(Made.predicate(e -> rotated(list) && e.equals("a"))), () -> view.replaceAll(Made.operator(e -> rotated(list))), () -> view.sort(Made.comparator((a, b) -> rotated(list) ? -1 : 1)), () -> {
                Iterator<Object> all = view.iterator();
                all.next();
                Collections.rotate(list, 1);
                all.remove();
            })) {
                list.clear();
                list.addAll(List.of("a", "b", "c", "d"));
                assertThatThrownBy(code::run).as(list.getClass().getName()).isInstanceOf(ConcurrentModificationException.class);
                assertThat(list).containsExactlyInAnyOrder("a", "b", "c", "d");
            }
        }
        for (Map<Object, Object> map : List.<Map<Object, Object>>of(new HashMap<>(), new LinkedHashMap<>(), new TreeMap<>(), new ConcurrentHashMap<>())) {
            Map<Object, Object> view = change(map);
            Runnable            swap = () -> {
                map.remove("a");
                map.put("c", 3);
            };
            for (Consumer<Map<Object, Object>> code : List.<Consumer<Map<Object, Object>>>of(m -> m.keySet().removeIf(Made.predicate(k -> {
                if (k.equals("b")) {swap.run();}
                return k.equals("a");
            })), m -> m.compute("a", Made.biFunction((k, v) -> run(swap) ? null : 1)), m -> m.compute("a", Made.biFunction((k, v) -> run(swap))), m -> m.computeIfAbsent("c", Made.function(k -> run(swap))))) {
                map.clear();
                map.putAll(Map.of("a", 1, "b", 2));
                assertThatThrownBy(() -> code.accept(view)).as(map.getClass().getName()).isInstanceOf(ConcurrentModificationException.class);
                assertThat(map).isEqualTo(Map.of("b", 2, "c", 3));
            }
        }
    }

    private static boolean rotated(List<Object> list) {
        if (list.get(0).equals("a")) {Collections.rotate(list, 1);}
        return true;
    }

    /** An evaluation inside this one has locks and views of its own. */
    @Test
    void theKeysAreLookedAtAgainAfterAnInnerEvaluation() {
        Map<Object, Object> host = new HashMap<>();
        Map<Object, Object> view = change(host);
        view.put("a", 1);
        try (Meter meter = Meter.open(Limits.DEFAULT, boundary.meter)) {
            Map<Object, Object> inner = ScriptMap.cast(new Boundary(new Values(meter, BoundaryTest.HOST_OBJECTS), 20).enterToChange(host));
            inner.clear();
            inner.put(5L, 1);
        }
        assertThatThrownBy(() -> view.put("b", 1)).isInstanceOf(SecurityException.class);
        assertThat(host).isEqualTo(Map.of(5L, 1));
    }

    @Test
    void anEntryShowsAndChangesWhatIsInTheMapNow() {
        for (Map<Object, Object> host : List.<Map<Object, Object>>of(new HashMap<>(), new LinkedHashMap<>(16, 0.75f, true), new TreeMap<>())) {
            host.putAll(Map.of("a", 1));
            Map<Object, Object>       view  = change(host);
            Map.Entry<Object, Object> entry = view.entrySet().iterator().next();
            view.put("a", 2);
            assertThat(entry.getValue()).isEqualTo(2);
            assertThat(entry.setValue(1)).isEqualTo(2);
            assertThat(host).isEqualTo(Map.of("a", 1));
            assertThat(view.compute("a", Made.biFunction((k, v) -> {
                host.put("a", 7);
                return v;
            }))).isEqualTo(1);
            assertThat(host).isEqualTo(Map.of("a", 1));
        }
        Map<Object, Object> used = new LinkedHashMap<>(16, 0.75f, true);
        used.put("a", 1);
        used.put("b", 2);
        Map<Object, Object> view = change(used);
        for (Map.Entry<Object, Object> entry : view.entrySet()) {entry.setValue((Integer) entry.getValue() + 1);}
        assertThat(used).hasToString("{a=2, b=3}");
    }

    /** Someone who changes the array in place and gives it back expects that to count. */
    @Test
    void whatIsWrittenIntoAnArrayIsStored() {
        List<Object> list = new ArrayList<>(List.of(new int[] {1}, Optional.of(new int[] {1})));
        this.<List<Object>>change(list).replaceAll(Made.operator(e -> {
            ((int[]) (e instanceof Optional<?> o ? o.get() : e))[0] = 9;
            return e;
        }));
        assertThat((int[]) list.get(0)).containsExactly(9);
        assertThat((int[]) ((Optional<?>) list.get(1)).get()).containsExactly(9);
        Map<Object, Object> map = new HashMap<>(Map.of("a", new int[] {1}));
        this.<Map<Object, Object>>change(map).compute("a", Made.biFunction((k, v) -> {
            ((int[]) v)[0] = 9;
            return v;
        }));
        assertThat((int[]) map.get("a")).containsExactly(9);
    }

    @Test
    void iteratorsAndStreamsOfTheHost() {
        List<Object>     inner = new ArrayList<>(List.of(1));
        List<Object>     host  = new ArrayList<>(List.of(inner));
        Iterator<Object> all   = read(host.iterator());
        assertThat((Object) read(all)).isSameAs(all);
        List<Object> got = ScriptMap.cast(all.next());
        assertThatThrownBy(() -> got.add(2)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(all::remove).isInstanceOf(UnsupportedOperationException.class);
        assertThat(host).isEqualTo(List.of(List.of(1)));
        assertThatThrownBy(() -> read(host.stream())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> boundary.argument(this.<List<Object>>change(host).iterator(), Object.class)).isInstanceOf(SecurityException.class);
    }

    /** With a clock that goes on at each look, the time can end at any of them. */
    @Test
    void theTimeEndsBetweenChanges() {
        for (int nanos = 1; ; nanos++) {
            List<Object>    host  = new java.util.Vector<>(List.of(1, 2, 3, 4));
            long[]          now   = {0};
            List<Object>    java  = new ArrayList<>(host);
            boolean         isEnd = false;
            Meter           meter = Meter.open(Limits.DEFAULT.withTime(Duration.ofNanos(nanos)), null, () -> now[0]++);
            int             done  = 0;
            try {
                List<Object>     view = ScriptMap.cast(new Boundary(new Values(meter, BoundaryTest.HOST_OBJECTS), 20).enterToChange(host));
                Iterator<Object> all  = view.iterator();
                while (all.hasNext()) {
                    all.next();
                    all.remove();
                    done++;
                }
                view.add(5);
                done++;
                view.removeIf(Made.predicate(e -> true));
                done++;
                isEnd = true;
            } catch (LimitReached e) {
                assertThat(e.limit()).isEqualTo(Limit.TIME);
            }
            assertThat(host).isEqualTo(done < 5 ? java.subList(Math.min(done, 4), 4) : done == 5 ? List.of(5) : List.of());
            if (isEnd) {
                assertThat(nanos).isGreaterThan(20);
                return;
            }
        }
    }

    @Test
    void removingInALoopOverALinkedListIsNotQuadratic() {
        for (boolean isForward : new boolean[] {true, false}) {
            LinkedList<Object> host = new LinkedList<>();
            for (int i = 0; i < 20_000; i++) {host.add(i);}
            Boundary         own  = boundary(Limits.DEFAULT);
            Deque<Object>    view = ScriptMap.cast(own.enterToChange(host));
            Iterator<Object> all  = isForward ? view.iterator() : view.descendingIterator();
            while (all.hasNext()) {
                if ((Integer) all.next() % 2 == 0) {all.remove();}
            }
            assertThat(host).hasSize(10_000).allMatch(e -> (Integer) e % 2 == 1);
            assertThat(own.meter.steps()).isLessThan(400_000);
        }
    }

    @Test
    void viewsOfOneCollectionForTheHostAreEqual() {
        Map<Object, Object> map  = new HashMap<>(Map.of("a", 1));
        List<Object>        view = ScriptMap.cast(boundary.argument(read(new ArrayList<>(List.of(map.values(), new ArrayDeque<>(List.of(1))))), List.class));
        assertThat(view.get(0)).isEqualTo(view.get(0));
        assertThat(view.get(1)).isEqualTo(view.get(1)).isNotEqualTo(view.get(0));
        assertThat(view.hashCode()).isEqualTo(view.hashCode());
    }

    @Test
    void eachIteratorCharges() {
        List<Object>       host = new LinkedList<>(List.of(1, 2));
        ScriptDeque<Object> deque = new ScriptDeque<>(boundary.values);
        for (Iterator<?> all : List.<Iterator<?>>of(list(1, 2).iterator(), list(1, 2).subList(0, 1).iterator(), deque.iterator(), deque.descendingIterator(), this.<List<Object>>change(host).iterator(), this.<List<Object>>read(host).iterator(),
                                                    this.<Deque<Object>>change(host).descendingIterator(), this.<Deque<Object>>read(host).descendingIterator(), this.<Set<Object>>read(Set.of(1)).iterator(), this.<Iterator<Object>>read(host.iterator()),
                                                    new FixedMap<>(boundary.values, new Object[] {1, 2}, true, true).entrySet().iterator(), this.<Collection<Object>>read(new ArrayDeque<>()).iterator())) {
            assertThat(all).isInstanceOf(ScriptIterator.class);
            all.forEachRemaining(Made.consumer(e -> {}));
            long before = boundary.meter.steps();
            all.forEachRemaining(Made.consumer(e -> {}));
            assertThat(boundary.meter.steps()).isGreaterThan(before);
        }
    }

    // From the review of step 9

    /** A view that a member of the host got is a collection like any other to it, but its iterator must not come back as it is. */
    @Test
    void anIteratorOfAViewForTheHostIsWrapped() {
        int[] array = {1};
        for (Collection<Object> host : List.<Collection<Object>>of(new LinkedHashSet<>(), new LinkedList<>(), new ArrayList<>())) {
            host.add(array);
            Collection<Object> passed = ScriptMap.cast(boundary.argument(read(host), Collection.class));
            Iterator<Object>   all    = read(passed.iterator());
            assertThat(all).isInstanceOf(ScriptIterator.class);
            ((int[]) all.next())[0] = 99;
            assertThat(array[0]).isEqualTo(1);
        }
        Iterator<Object> ofAnother = list(boundary(Limits.DEFAULT), 1).iterator();
        assertThatThrownBy(() -> read(ofAnother)).isInstanceOf(SecurityException.class);
    }

    /** Lists of the JDK that refuse something when others are replaced already. */
    @Test
    void aListThatRefusesInTheMiddleIsAsBefore() {
        List<List<Object>> fixed = new ArrayList<>(List.of(Collections.synchronizedList(Arrays.asList(1, 2, 3, 4)), Collections.checkedList(Arrays.asList(1, 2, 3, 4), Object.class), Arrays.asList(1, 2, 3, 4)));
        for (List<Object> host : fixed) {
            List<Object> view = change(host);
            for (Runnable code : List.<Runnable>of(() -> view.removeIf(Made.predicate(e -> e.equals(2))), () -> view.removeAll(list(2)), () -> view.retainAll(list(1, 3)))) {
                assertThatThrownBy(code::run).isInstanceOf(UnsupportedOperationException.class);
                assertThat(host).containsExactly(1, 2, 3, 4);
            }
        }
        for (List<Object> host : List.<List<Object>>of(ScriptMap.cast(Arrays.asList("a", "b", "c")), ScriptMap.cast(Collections.checkedList(new ArrayList<>(List.of("a", "b", "c")), String.class)),
                                                       ScriptMap.cast(Collections.checkedList(new LinkedList<>(List.of("a", "b", "c")), String.class)))) {
            assertThatThrownBy(() -> this.<List<Object>>change(host).replaceAll(Made.operator(e -> e.equals("c") ? 1 : e + "!"))).isInstanceOfAny(ArrayStoreException.class, ClassCastException.class);
            assertThat(host).containsExactly("a", "b", "c");
        }
    }

    /** Copies all for each element, behind a wrapper that hides it. */
    @Test
    void aSlowListIsStoppedByTheClockAndIsAsBefore() {
        List<Object> host = Collections.synchronizedList(new CopyOnWriteArrayList<>(Collections.nCopies(60_000, 1)));
        Boundary     own  = boundary(Limits.DEFAULT.withTime(Duration.ofMillis(200)));
        MeterTest.assertOver(Limit.TIME, () -> ScriptMap.<List<Object>>cast(own.enterToChange(host)).replaceAll(Made.operator(e -> 2)));
        assertThat(host).hasSize(60_000).allMatch(e -> e.equals(1));
    }

    @Test
    void removingFromManyPartsOfALinkedListIsNotSlow() {
        List<Object> host = new LinkedList<>(Collections.nCopies(20_000, 1));
        List<Object> part = change(host);
        for (int i = 0; i < 2000; i++) {part = part.subList(0, part.size());}
        List<Object> last  = part;
        long         start = System.nanoTime();
        last.removeIf(Made.predicate(e -> true));
        assertThat(host).isEmpty();
        assertThat(System.nanoTime() - start).isLessThan(20_000L * boundary.meter.steps());
    }

    /** An equals that is granted can be code of the script. */
    @Test
    void theElementThatWasFoundIsRemoved() {
        for (List<Object> host : List.<List<Object>>of(new ArrayList<>(), new LinkedList<>())) {
            host.addAll(List.of("a", "b", "c", "d"));
            Others rotates = new Others() {
                @Override
                public boolean equal(Object left, Object right) {
                    if (right.equals("b")) {
                        Collections.rotate(host, 1);
                        return true;
                    }
                    return false;
                }

                @Override
                public int hash(Object object) {
                    return 1;
                }

                @Override
                public int compare(Object left, Object right) {
                    return 0;
                }

                @Override
                public String text(Object object) {
                    return "";
                }
            };
            Boundary     own  = new Boundary(new Values(Meter.open(Limits.DEFAULT), rotates), 20);
            List<Object> view = ScriptMap.cast(own.enterToChange(host));
            assertThatThrownBy(() -> view.remove(new ValuesTest.Host("x"))).isInstanceOf(ConcurrentModificationException.class);
            assertThat(host).hasSize(4);
        }
    }

    @Test
    void replacingInALoopThatRemovesWorksAsInJava() {
        for (List<Object> host : List.<List<Object>>of(new ArrayList<>(List.of(1, 2, 3)), new LinkedList<>(List.of(1, 2, 3)))) {
            List<Object>     view = change(host);
            Iterator<Object> all  = view.iterator();
            all.next();
            view.set(0, 9);
            all.remove();
            assertThat(host).containsExactly(2, 3);
            Iterator<Object> other = view.iterator();
            other.next();
            ScriptCollections.reverse(boundary.values, view);
            assertThat(other.next()).isEqualTo(2);
        }
        List<Object>     own   = list(1, 2, 3);
        List<Object>     part  = own.subList(0, 2);
        Iterator<Object> loop  = own.iterator();
        ScriptCollections.reverse(boundary.values, own);
        assertThat(loop.next()).isEqualTo(3);
        assertThat(part.get(1)).isEqualTo(2);
    }

    @Test
    void anEntryIsLiveInEachWay() {
        for (Map<Object, Object> host : List.<Map<Object, Object>>of(new HashMap<>(), new LinkedHashMap<>(), new TreeMap<>())) {
            host.put("a", 1);
            Map<Object, Object>       view  = change(host);
            Map.Entry<Object, Object> entry = view.entrySet().iterator().next();
            Map.Entry<Object, Object> two   = ScriptCollections.mapEntry(boundary.values, "a", 2);
            view.put("a", 2);
            assertThat(entry.toString()).isEqualTo("a=2");
            assertThat(entry.equals(two)).isTrue();
            assertThat(two.equals(entry)).isTrue();
            assertThat(entry.hashCode()).isEqualTo(two.hashCode());
            assertThat(ScriptCollections.entryCopyOf(boundary.values, entry).toString()).isEqualTo("a=2");
            assertThat(boundary.result(entry)).isEqualTo(Map.entry("a", 2));
            assertThat(ScriptComparators.comparingByValue(boundary.values).compare(entry, two)).isZero();
        }
    }

    /** Whichever of two evaluations changed the map last, the other one looks at the keys again. */
    @Test
    void neitherOfTwoEvaluationsCanMixTheKeys() {
        Map<Object, Object> host  = new HashMap<>();
        Map<Object, Object> outer = change(host);
        try (Meter meter = Meter.open(Limits.DEFAULT, boundary.meter)) {
            Map<Object, Object> inner = ScriptMap.cast(new Boundary(new Values(meter, BoundaryTest.HOST_OBJECTS), 20).enterToChange(host));
            inner.put("a", 1);
            outer.clear();
            outer.put(5L, 1);
            assertThatThrownBy(() -> inner.put("b", 1)).isInstanceOf(SecurityException.class);
            assertThat(host).isEqualTo(Map.of(5L, 1));
        }
    }

    @Test
    void replaceAllNoticesAValueThatTheHostChanged() {
        Map<Object, Object> host = new TreeMap<>(Map.of("a", 1, "b", 2));
        assertThatThrownBy(() -> this.<Map<Object, Object>>change(host).replaceAll(Made.biFunction((k, v) -> {
            host.put("b", 99);
            return v;
        }))).isInstanceOf(ConcurrentModificationException.class);
        assertThat(host).isEqualTo(Map.of("a", 1, "b", 99));
    }

    @Test
    void aConcurrentMapCanBeChangedInALoop() {
        Map<Object, Object> host = new ConcurrentHashMap<>(Map.of("a", 1, "b", 2, "c", 3));
        Map<Object, Object> view = change(host);
        for (Object key : view.keySet()) {view.remove(key);}
        assertThat(host).isEmpty();
    }

    /** A HashMap makes new entries of many with equal hashes, and those that were read before belong to nothing any more. */
    @Test
    void aKeptEntryIsStoredAlsoIfTheMapHasMadeAnother() {
        Map<Object, Object> host = new HashMap<>(256);
        host.put("AaAaAaAa", 1);
        Map<Object, Object>       view  = change(host);
        Map.Entry<Object, Object> entry = view.entrySet().iterator().next();
        for (int i = 1; i < 16; i++) {
            StringBuilder key = new StringBuilder();
            for (int bit = 0; bit < 4; bit++) {key.append((i >> bit & 1) == 0 ? "Aa" : "BB");}
            view.put(key.toString(), i);
        }
        entry.setValue(7);
        assertThat(host.get("AaAaAaAa")).isEqualTo(7);
    }
}
