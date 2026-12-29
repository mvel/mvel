package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Maps, sets and deques: limits, changes while in use, and that no method is missing. */
@Timeout(60)
class ScriptMapTest {

    private static final Map<String, Function<Values, ScriptMap<Object, Object>>> MAPS = Map.of("table", ScriptHashMap::new, "tree", v -> new ScriptTreeMap<>(v, null),
                                                                                                "tree with comparator", v -> new ScriptTreeMap<>(v, Made.comparator((a, b) -> ((Integer) a).compareTo((Integer) b))));

    private final Values values = ValuesTest.values(Limits.DEFAULT);

    private static <M extends Map<Object, Object>> M fill(M map, int size) {
        for (int i = 0; i < size; i++) {map.put(i, i);}
        return map;
    }

    private static ScriptArrayList<Object> list(Values values, Object... elements) {
        return new ScriptArrayList<>(values, elements.clone(), elements.length);
    }

    private static Map<String, Consumer<ScriptMap<Object, Object>>> calls() {
        Map<String, Consumer<ScriptMap<Object, Object>>> calls = new LinkedHashMap<>();
        calls.put("containsValue", m -> m.containsValue(-1));
        calls.put("putAll", m -> m.putAll(m));
        calls.put("forEach", m -> m.forEach(Made.biConsumer((k, v) -> {})));
        calls.put("replaceAll", m -> m.replaceAll(Made.biFunction((k, v) -> v)));
        calls.put("hashCode", ScriptMap::hashCode);
        calls.put("toString", ScriptMap::toString);
        calls.put("loop", m -> {for (Object ignored : m.entrySet()) {}});
        calls.put("removeIf", m -> m.keySet().removeIf(Made.predicate(k -> false)));
        calls.put("removeIf all", m -> m.values().removeIf(Made.predicate(v -> true)));
        calls.put("retainAll", m -> m.keySet().retainAll(m.keySet()));
        calls.put("equals", m -> m.equals(fill(new ScriptHashMap<>(m.values), m.count())));
        calls.put("keySet equals", m -> m.keySet().equals(fill(new ScriptHashMap<>(m.values), m.count()).keySet()));
        return calls;
    }

    @Test
    void eachElementThatIsTouchedCostsAStep() {
        MAPS.forEach((kind, make) -> calls().forEach((name, call) -> {
            long small = steps(make, 10, call);
            long large = steps(make, 10_000, call);
            assertThat(large).as(kind + " " + name).isBetween(10_000L, 1_000_000L);
            assertThat(small).as(kind + " " + name).isLessThan(500);
        }));
        for (Consumer<ScriptMap<Object, Object>> small : List.<Consumer<ScriptMap<Object, Object>>>of(m -> m.put(5, 6), m -> m.get(7), m -> m.remove(3), Map::size, Map::keySet)) {
            MAPS.forEach((kind, make) -> assertThat(steps(make, 10_000, small)).as(kind).isBetween(1L, 70L));
        }
    }

    private static long steps(Function<Values, ScriptMap<Object, Object>> make, int size, Consumer<ScriptMap<Object, Object>> call) {
        Values                    own    = ValuesTest.values(Limits.DEFAULT);
        ScriptMap<Object, Object> map    = fill(make.apply(own), size);
        long                      before = own.meter.steps();
        call.accept(map);
        return own.meter.steps() - before;
    }

    /** These numbers have to be the same on each JDK. */
    @Test
    void theNumberOfStepsIsAlwaysTheSame() {
        Map<String, Long> steps = new LinkedHashMap<>();
        calls().forEach((name, call) -> steps.put(name, steps(MAPS.get("table"), 1000, call)));
        List<Object> shuffled = new ArrayList<>(IntStream.range(0, 1000).boxed().toList());
        Collections.shuffle(shuffled, new java.util.Random(1));
        steps.put("tree", ValuesTest.steps(v -> {
            ScriptMap<Object, Object> tree = MAPS.get("tree").apply(v);
            for (Object key : shuffled) {tree.put(key, key);}
            for (int i = 0; i < 500; i++) {tree.remove(i * 2);}
        }));

        assertThat(steps.toString()).isEqualTo("{containsValue=1002, putAll=3252, forEach=1001, replaceAll=1252, hashCode=2001, toString=2001, loop=1002, removeIf=1002, "
                                             + "removeIf all=1159, retainAll=4003, equals=5255, keySet equals=5508, tree=14787}");
    }

    @Test
    void keysWithEqualHashesAreStopped() {
        List<Object> keys = List.of("AaAa", "BBBB", "AaBB", "BBAa");
        List<Object> many = new ArrayList<>(List.of(""));
        for (int i = 0; i < 6; i++) {
            List<Object> longer = new ArrayList<>();
            for (Object start : many) {for (Object end : keys) {longer.add("" + start + end);}}
            many = longer;
        }
        assertThat(many).hasSize(4096);
        List<Object> same = many;
        Values       own  = ValuesTest.values(Limits.DEFAULT);
        ScriptHashMap<Object, Object> map = new ScriptHashMap<>(own);
        MeterTest.assertOver(Limit.STEPS, () -> {for (Object key : same) {map.put(key, 1);}});
        assertThat(map.count()).isBetween(1000, 2000);
        assertThat(own.meter.steps()).isLessThanOrEqualTo(1_000_000);
    }

    @Test
    void memoryIsCharged() {
        MAPS.forEach((kind, make) -> {
            Values own = ValuesTest.values(Limits.DEFAULT.withSteps(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(1)));
            ScriptMap<Object, Object> map = make.apply(own);
            MeterTest.assertOver(Limit.MEMORY, () -> fill(map, Integer.MAX_VALUE));
            assertThat(map.count()).as(kind).isBetween(100_000, 1_000_000);
        });
        MeterTest.assertOver(Limit.MEMORY, () -> {
            ScriptHashMap<Object, Object> map = new ScriptHashMap<>(ValuesTest.values(Limits.DEFAULT));
            while (true) {map.clear();}
        });
        MeterTest.assertOver(Limit.MEMORY, () -> {
            ScriptDeque<Object> deque = new ScriptDeque<>(ValuesTest.values(Limits.DEFAULT.withSteps(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(1))));
            while (true) {deque.add(1);}
        });
        for (Function<ScriptMap<Object, Object>, Object> view : List.<Function<ScriptMap<Object, Object>, Object>>of(m -> m.keySet().iterator(), m -> m.entrySet().toArray())) {
            MeterTest.assertOver(Limit.MEMORY, () -> {
                ScriptMap<Object, Object> map = fill(new ScriptHashMap<>(ValuesTest.values(Limits.DEFAULT.withSteps(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(1)))), 10);
                while (true) {view.apply(map);}
            });
        }
    }

    /** What a map once held costs nothing any more. */
    @Test
    void anEmptiedMapIsCheapToGoThrough() {
        assertThat(ValuesTest.steps(v -> {
            ScriptHashMap<Object, Object> map = fill(new ScriptHashMap<>(v), 10_000);
            map.keySet().removeIf(Made.predicate(k -> true));
            long before = v.meter.steps();
            for (int i = 0; i < 100; i++) {map.forEach(Made.biConsumer((k, e) -> {}));}
            assertThat(v.meter.steps() - before).isEqualTo(100);
        })).isLessThan(200_000);
    }

    @Test
    void aMapInsideItselfOrSharedManyTimesIsStopped() {
        for (Consumer<Object> call : List.<Consumer<Object>>of(Object::hashCode, Object::toString)) {
            Values own    = ValuesTest.values(Limits.DEFAULT);
            Object shared = "x";
            for (int i = 0; i < 27; i++) {shared = new FixedMap<>(own, new Object[] {1, shared, 2, shared}, true, true);}
            Object last = shared;
            MeterTest.assertOver(Limit.STEPS, () -> call.accept(last));
        }
        ScriptHashMap<Object, Object> itself = new ScriptHashMap<>(values);
        itself.put(1, itself);
        assertThat(itself).hasToString("{1=(this Map)}");
        MeterTest.assertOver(Limit.DEPTH, itself::hashCode);

        Values own = ValuesTest.values(Limits.DEFAULT);
        ScriptHashMap<Object, Object> viaView = new ScriptHashMap<>(own);
        viaView.put(1, viaView.entrySet());
        MeterTest.assertOver(Limit.DEPTH, viaView::toString);
        ScriptDeque<Object> deque = new ScriptDeque<>(ValuesTest.values(Limits.DEFAULT));
        deque.add(deque);
        assertThat(deque).hasToString("[(this Collection)]");
    }

    @Test
    void aMapCannotBeChangedWhileItIsInUse() {
        List<Consumer<ScriptMap<Object, Object>>> changes = List.of(m -> m.put(9, 9), m -> m.put(1, 9), m -> m.remove(1), Map::clear, m -> m.putIfAbsent(9, 1), m -> m.replace(1, 5), m -> m.replace(1, 1, 5),
                m -> m.remove(1, 1), m -> m.putAll(fill(new ScriptHashMap<>(m.values), 1)), m -> m.replaceAll(Made.biFunction((k, v) -> v)), m -> m.computeIfAbsent(9, Made.function(k -> 1)), m -> m.compute(1, Made.biFunction((k, v) -> null)),
                m -> m.computeIfPresent(1, Made.biFunction((k, v) -> 5)), m -> m.merge(1, 1, Made.biFunction((a, b) -> 5)), m -> m.keySet().remove(1), m -> m.values().removeIf(Made.predicate(v -> true)), m -> m.entrySet().clear(),
                m -> m.keySet().retainAll(list(m.values)), m -> m.values().removeAll(m.values()), m -> m.entrySet().iterator().next().setValue(5), m -> {
                    Iterator<?> all = m.keySet().iterator();
                    all.next();
                    all.remove();
                });
        MAPS.forEach((kind, make) -> {
            for (Consumer<ScriptMap<Object, Object>> change : changes) {
                ScriptMap<Object, Object> map = fill(make.apply(values), 3);
                assertRefused(() -> map.replaceAll(Made.biFunction((k, v) -> run(() -> change.accept(map)))));
                assertRefused(() -> map.computeIfAbsent(7, Made.function(k -> run(() -> change.accept(map)))));
                assertRefused(() -> map.computeIfPresent(1, Made.biFunction((k, v) -> run(() -> change.accept(map)))));
                assertRefused(() -> map.compute(1, Made.biFunction((k, v) -> run(() -> change.accept(map)))));
                assertRefused(() -> map.merge(1, 1, Made.biFunction((k, v) -> run(() -> change.accept(map)))));
                assertRefused(() -> map.keySet().removeIf(Made.predicate(k -> run(() -> change.accept(map)))));
                assertRefused(() -> map.values().removeIf(Made.predicate(k -> run(() -> change.accept(map)))));

                assertThat(map).as(kind).hasToString("{0=0, 1=1, 2=2}");
                assertThat(map.locks).isZero();
            }
        });
        ScriptMap<?, ?>[]             tree     = {null};
        ScriptTreeMap<Object, Object> changing = new ScriptTreeMap<>(values, Made.comparator((a, b) -> {
            if (tree[0] != null) {tree[0].clear();}
            return ((Integer) a).compareTo((Integer) b);
        }));
        fill(changing, 3);
        tree[0] = changing;
        assertRefused(() -> changing.get(1));
        assertRefused(() -> changing.put(5, 1));
        assertRefused(() -> changing.put(1, 1));
        assertRefused(() -> changing.remove(1));
        assertRefused(() -> changing.floorKey(1));
        tree[0] = null;
        assertThat(changing).hasToString("{0=0, 1=1, 2=2}");
    }

    private static void assertRefused(Runnable code) {
        assertThatThrownBy(code::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("while one of its methods goes through it");
    }

    private static boolean run(Runnable code) {
        code.run();
        return true;
    }

    /** An equals or hashCode of the script, which can change the map that is being searched. */
    @Test
    void anEqualsCannotChangeWhatIsSearched() {
        record Key(int id) implements Comparable<Key> {
            @Override
            public int compareTo(Key other) {
                throw new AssertionError("not through the meter");
            }
        }
        Runnable[] action = {() -> {}};
        Values own = new Values(Meter.open(Limits.DEFAULT), new Others() {
            @Override
            public boolean equal(Object left, Object right) {
                action[0].run();
                return ((Key) left).id == ((Key) right).id;
            }

            @Override
            public int hash(Object object) {
                action[0].run();
                return 1;
            }

            @Override
            public int compare(Object left, Object right) {
                action[0].run();
                return Integer.compare(((Key) left).id, ((Key) right).id);
            }

            @Override
            public String text(Object object) {
                action[0].run();
                return "k";
            }
        });
        for (ScriptMap<Object, Object> map : List.of(new ScriptHashMap<Object, Object>(own), new ScriptTreeMap<Object, Object>(own, null))) {
            map.put(new Key(1), new Key(1));
            map.put(new Key(2), new Key(2));
            ScriptHashMap<Object, Object> other = new ScriptHashMap<>(own);
            other.putAll(map);
            for (ScriptMap<Object, Object> changed : List.of(map, other)) {
                action[0] = changed::clear;
                assertRefused(() -> map.equals(other));
                assertRefused(() -> map.keySet().equals(other.keySet()));
                assertRefused(() -> map.keySet().removeAll(other.keySet()));
                assertRefused(() -> map.values().retainAll(other.keySet()));
                assertRefused(() -> map.entrySet().containsAll(other.entrySet()));
            }
            action[0] = map::clear;
            assertRefused(() -> map.get(new Key(1)));
            assertRefused(() -> map.put(new Key(3), 1));
            assertRefused(() -> map.remove(new Key(1)));
            assertRefused(() -> map.remove(new Key(1), new Key(1)));
            assertRefused(() -> map.replace(new Key(1), new Key(1), 1));
            assertRefused(() -> map.containsValue(new Key(3)));
            assertRefused(map::hashCode);
            assertRefused(map::toString);
            assertRefused(() -> map.values().toString());
            action[0] = () -> {};
            assertThat(map.count() + other.count()).isEqualTo(4);
            assertThat(map.locks + other.locks).isZero();
        }
        ScriptDeque<Object> deque = new ScriptDeque<>(own);
        deque.add(new Key(1));
        action[0] = deque::clear;
        assertRefused(() -> deque.contains(new Key(2)));
        assertRefused(() -> deque.remove(new Key(2)));
        assertRefused(() -> deque.removeAll(list(own, new Key(2))));
        assertRefused(deque::toString);
        assertRefused(() -> deque.removeIf(Made.predicate(e -> run(() -> deque.add(1)))));
        assertThat(deque.count()).isEqualTo(1);
    }

    /** The function sees the map, and what it looks for there must not decide where the new entry goes. */
    @Test
    void aFunctionCanLookIntoTheMap() {
        ScriptHashMap<Object, Object> map = fill(new ScriptHashMap<>(values), 5);

        assertThat(map.computeIfAbsent(100, Made.function(k -> map.get(3)))).isEqualTo(3);
        assertThat(map.compute(101, Made.biFunction((k, v) -> map.get(4)))).isEqualTo(4);

        assertThat(map.get(100)).isEqualTo(3);
        assertThat(map.get(101)).isEqualTo(4);
    }

    @Test
    void aLoopNoticesChanges() {
        MAPS.forEach((kind, make) -> {
            ScriptMap<Object, Object> map = fill(make.apply(values), 3);
            assertThatThrownBy(() -> {for (Object key : map.keySet()) {map.remove(key);}}).isInstanceOf(ConcurrentModificationException.class);
            assertThatThrownBy(() -> map.forEach(Made.biConsumer((k, v) -> map.put(9, 9)))).isInstanceOf(ConcurrentModificationException.class);
            map.forEach(Made.biConsumer((k, v) -> map.put(k, 7)));
            assertThat(map).hasToString("{1=7, 2=7, 9=7}");
        });
        ScriptDeque<Object> deque = new ScriptDeque<>(values);
        deque.add(1);
        deque.add(2);
        assertThatThrownBy(() -> {for (Object e : deque) {deque.add(e);}}).isInstanceOf(ConcurrentModificationException.class);
    }

    /** At whatever step the limit comes, a map is as before a call or as after it. */
    @Test
    void theLimitComesBetweenChanges() {
        List<Consumer<Map<Object, Object>>> script = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            int key = i * 16;
            script.add(m -> m.put(key, key));
        }
        Collections.addAll(script, m -> m.remove(32), m -> m.keySet().removeIf(Made.predicate(k -> (Integer) k > 150)), m -> m.replaceAll(Made.biFunction((k, v) -> 1)), m -> m.merge(16, 5, Made.biFunction((a, b) -> (Integer) a + (Integer) b)),
                           m -> m.computeIfAbsent(7, Made.function(k -> 7)), m -> m.values().remove(6), m -> m.entrySet().iterator().next().setValue(8), m -> m.compute(7, Made.biFunction((k, v) -> null)), Map::clear);
        MAPS.forEach((kind, make) -> {
            Map<Object, Object> java   = kind.equals("table") ? new LinkedHashMap<>() : new TreeMap<>();
            List<String>        states = new ArrayList<>(List.of("{}"));
            for (Consumer<Map<Object, Object>> call : script) {
                call.accept(java);
                states.add(java.toString());
            }
            boolean isMemory = false;
            for (int limit = 1; ; limit++) {
                Limits                    limits = isMemory ? Limits.DEFAULT.withAllocatedBytes(200 + 8 * limit) : Limits.DEFAULT.withSteps(limit);
                ScriptMap<Object, Object> map;
                try {
                    map = make.apply(ValuesTest.values(limits));
                } catch (LimitReached e) {
                    continue; // not even an empty one
                }
                int                       done = 0;
                try {
                    for (Consumer<Map<Object, Object>> call : script) {
                        call.accept(map);
                        done++;
                    }
                    assertThat(limit).isGreaterThan(100);
                    if (isMemory) {return;}
                    isMemory = true;
                    limit    = 0;
                } catch (LimitReached e) {
                    assertThat(raw(map)).as(kind + " limit " + limit).isEqualTo(states.get(done));
                    assertThat(map.locks).isZero();
                }
            }
        });
    }

    private static String raw(ScriptMap<Object, Object> map) {
        Map<Object, Object> copy = new LinkedHashMap<>();
        map.nodes().forEachRemaining(Made.consumer(n -> copy.put(n.key, n.value)));
        assertThat(copy).hasSize(map.count());
        return copy.toString();
    }

    @Test
    void afterItsEvaluationAMapIsOfNoUse() {
        MAPS.forEach((kind, make) -> {
            Values                    own = ValuesTest.values(Limits.DEFAULT);
            ScriptMap<Object, Object> map = fill(make.apply(own), 3);
            Iterator<?>               all = map.keySet().iterator();
            Map.Entry<Object, Object> entry = map.entrySet().iterator().next();
            ScriptDeque<Object>       deque = new ScriptDeque<>(own);
            own.meter.close();
            List<Runnable> uses = new ArrayList<>(List.of(all::next, entry::getKey, () -> entry.setValue(1), () -> map.put(1, 1), () -> map.get(1), map::size, map::keySet, () -> deque.add(1), deque::poll));
            calls().forEach((name, call) -> uses.add(() -> call.accept(map)));
            for (Runnable use : uses) {assertThatThrownBy(use::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("has ended");}
        });
    }

    @Test
    void mapsOfTheHostAreNoArguments() {
        ScriptHashMap<Object, Object> map = fill(new ScriptHashMap<>(values), 1);

        assertThatThrownBy(() -> map.putAll(new HashMap<>())).isInstanceOf(SecurityException.class).hasMessage("java.util.HashMap is not a map of this script");
        assertThat(map.equals(new HashMap<>(Map.of(0, 0)))).isFalse();
        assertThatThrownBy(() -> map.keySet().removeAll(new ArrayList<>())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> new ScriptDeque<>(values).addAll(new ArrayList<>())).isInstanceOf(SecurityException.class);
    }

    /** A default method of the JDK would work, but not be charged fully. */
    @Test
    void eachMethodAScriptCanCallIsOurOwn() {
        List<String> notGranted = List.of("wait", "notify", "notifyAll", "getClass", "reversed", "sequencedKeySet", "sequencedValues", "sequencedEntrySet", "putFirst", "putLast", "comparator");
        List<Method> foreign    = new ArrayList<>();
        for (Class<?> type : List.of(ScriptHashMap.class, ScriptLinkedHashMap.class, FixedMap.class, ScriptTreeMap.class, ScriptHashSet.class, ScriptLinkedHashSet.class, KeySet.class, KeySet.Fixed.class,
                                     MapPart.OfValues.class, MapPart.OfEntries.class, ScriptDeque.class, ScriptEntry.Fixed.class, ScriptMap.Node.class,
                                     HostCollection.class, HostTable.OfMap.class, HostSet.class, HostEnds.OfDeque.class)) {
            for (Method method : type.getMethods()) {
                boolean isStatic  = java.lang.reflect.Modifier.isStatic(method.getModifiers());
                boolean isCovered = method.getDeclaringClass().getPackage() == ScriptMap.class.getPackage();
                boolean isOfSet   = method.getName().matches("(add|get|remove)(First|Last)") && !java.util.Deque.class.isAssignableFrom(type);
                if (!isStatic && !isCovered && !isOfSet && !notGranted.contains(method.getName())) {foreign.add(method);}
            }
        }
        assertThat(foreign).isEmpty();
    }
}
