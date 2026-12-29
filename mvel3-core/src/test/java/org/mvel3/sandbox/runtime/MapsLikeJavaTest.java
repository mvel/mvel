package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the same random calls on our maps, sets and deques and on those of the JDK. For {@code HashMap} that is a {@code LinkedHashMap}, as ours keep the order.
 *
 * <p>Differences that are wanted, besides those in {@link ListsLikeJavaTest}:
 * <ul>
 *     <li>A function of {@code computeIfAbsent} and the like that changes the map is refused at once. Java notices most such changes afterwards.</li>
 *     <li>A {@code TreeMap} without entries finds nothing for a key that has no order. Java throws a {@code ClassCastException}.</li>
 *     <li>A deque that changes while a loop goes through it always ends the loop. Java notices only some changes.</li>
 *     <li>In Java {@code ensureCapacity} ends a loop if the list has to grow. In ours it is only a hint, and changes nothing.</li>
 *     <li>What {@code Map.of} and {@code Set.of} give keeps the order. In Java it is another one in each run.</li>
 * </ul>
 */
class MapsLikeJavaTest extends LikeJava {

    private static final Comparator<Object> BY_TEXT = Made.comparator(Comparator.comparing(String::valueOf));

    @Test
    void hashMapsBehaveAsInJava() {
        for (int seed = 0; seed < SEEDS; seed++) {compare(new Random(seed), POOL, new ScriptHashMap<>(values), new LinkedHashMap<>(), 200);}
    }

    @Test
    void treeMapsBehaveAsInJava() {
        Object[] numbers = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        Object[] mixed   = {1, 2, 3, "a", null};
        for (int seed = 0; seed < SEEDS; seed++) {
            compare(new Random(seed), numbers, new ScriptTreeMap<>(values, null), new TreeMap<>(), 100);
            compare(new Random(seed), POOL, new ScriptTreeMap<>(values, BY_TEXT), new TreeMap<>(BY_TEXT), 100);
            Map<Object, Object> ours = new ScriptTreeMap<>(values, null);
            Map<Object, Object> java = new TreeMap<>();
            ours.put(5, "first");
            java.put(5, "first");
            same("mixed", ours, java, m -> {
                List<Object> results = new ArrayList<>();
                for (Object key : mixed) {
                    results.add(ValuesTest.outcome(() -> m.put(key, 1)));
                    results.add(ValuesTest.outcome(() -> m.get(key)));
                    results.add(ValuesTest.outcome(() -> m.remove(key)));
                }
                return results;
            });
        }
    }

    /** Maps of the host that a script may change, with the keys that are allowed. The host's own map has to be the same after each call, too. */
    @Test
    void mapsOfTheHostBehaveAsInJava() {
        isOfHost = true;
        Boundary boundary = new Boundary(values, 20);
        Object[] texts    = {"a", "b", "c", "Aa", "BB", "AaAa", "BBBB", "AaBB", "z"};
        Object[] numbers  = {0L, 1L, 2L, 3L, 1L << 32, -1L};
        for (int seed = 0; seed < SEEDS; seed++) {
            for (Object[] pool : new Object[][] {texts, numbers}) {
                for (Supplier<Map<Object, Object>> make : List.<Supplier<Map<Object, Object>>>of(LinkedHashMap::new, TreeMap::new)) {
                    Map<Object, Object> host = make.get();
                    Map<Object, Object> java = make.get();
                    compare(new Random(seed), pool, cast(boundary.enterToChange(host)), java, 60);
                    assertThat(host).isEqualTo(java);
                }
            }
        }
    }

    @Test
    void fixedMapsBehaveAsInJava() {
        isFixed = true;
        for (int seed = 0; seed < SEEDS; seed++) {
            Random              random = new Random(seed);
            Object[]            all    = some(random, 12);
            Object[]            pairs  = Arrays.copyOf(all, all.length & ~1);
            Map<Object, Object> java   = new LinkedHashMap<>();
            for (int i = 0; i < pairs.length; i += 2) {java.put(pairs[i], pairs[i + 1]);}
            compare(random, POOL, new FixedMap<>(values, pairs, false, false), Collections.unmodifiableMap(java), 40);
        }
    }

    @Test
    void whatIsMadeByOfRefusesNull() {
        Map<Object, Object> ours = new FixedMap<>(values, new Object[] {1, 2}, true, true);
        Map<Object, Object> java = Map.of(1, 2);
        same("null", ours, java, m -> outcomes(() -> m.get(null), () -> m.containsKey(null), () -> m.containsValue(null), () -> m.getOrDefault(null, 1), () -> m.keySet().contains(null),
                                               () -> m.values().contains(null), () -> m.get(1), () -> m.get(2), m::hashCode, m::toString));
        this.<Set<Object>>same("set", new KeySet.Fixed<>(values, new Object[] {1}, true, true), Set.of(1), s -> outcomes(() -> s.contains(null), () -> s.contains(1), () -> s.add(2), s::hashCode, s::toString));
        for (Object[] wrong : new Object[][] {{1, null}, {null, 1}, {1, 2, 1, 3}}) {
            assertThat(ValuesTest.outcome(() -> new FixedMap<>(values, wrong, true, true)))
                    .isEqualTo(ValuesTest.outcome(() -> wrong.length == 2 ? Map.of(wrong[0], wrong[1]) : Map.of(wrong[0], wrong[1], wrong[2], wrong[3])));
        }
        assertThat(ValuesTest.outcome(() -> new KeySet.Fixed<>(values, new Object[] {1, 1}, true, true))).isEqualTo(IllegalArgumentException.class);
    }

    private static List<Object> outcomes(java.util.concurrent.Callable<?>... calls) {
        return Arrays.stream(calls).map(ValuesTest::outcome).toList();
    }

    private void compare(Random random, Object[] pool, Map<Object, Object> ours, Map<Object, Object> java, int calls) {
        for (int i = 0; i < calls; i++) {
            String call = call(random, pool, ours, java);
            assertThat(content(ours)).as(call).isEqualTo(content(java));
        }
    }

    private static Object content(Map<?, ?> map) {
        List<Object> content = new ArrayList<>();
        map.forEach(Made.biConsumer((k, v) -> content.add(Arrays.asList(k, v))));
        return Arrays.asList(content, map.size(), map.isEmpty(), map.hashCode(), map.toString(), Arrays.asList(map.keySet().toArray()), Arrays.asList(map.values().toArray()),
                             map.keySet().hashCode(), map.entrySet().hashCode(), map.keySet().toString(), map.values().toString(), map.entrySet().toString());
    }

    private String call(Random random, Object[] pool, Map<Object, Object> ours, Map<Object, Object> java) {
        Object   key    = pool[random.nextInt(pool.length)];
        Object   other  = pool[random.nextInt(pool.length)];
        Object   value  = POOL[random.nextInt(POOL.length)];
        Object   next   = POOL[random.nextInt(POOL.length)];
        Object[] some   = random.ints(random.nextInt(4), 0, pool.length).mapToObj(i -> pool[i]).toArray();
        boolean  isSame = random.nextInt(8) == 0;
        // the function looks for something else in the map meanwhile, which has to do no harm
        switch (random.nextInt(34)) {
            case 0, 1, 2, 3, 4, 5: return same("put " + key + " " + value, ours, java, m -> m.put(key, value));
            case 6: return same("get " + key, ours, java, m -> Arrays.asList(m.get(key), m.getOrDefault(key, "other"), m.containsKey(key)));
            case 7: return same("containsValue " + value, ours, java, m -> m.containsValue(value));
            case 8, 9: return same("remove " + key, ours, java, m -> m.remove(key));
            case 10: return same("remove " + key + " " + value, ours, java, m -> m.remove(key, value));
            case 11: return same("putIfAbsent " + key + " " + value, ours, java, m -> m.putIfAbsent(key, value));
            case 12: return same("replace " + key + " " + value, ours, java, m -> m.replace(key, value));
            case 13: return same("replace " + key + " " + value + " " + next, ours, java, m -> m.replace(key, value, next));
            case 14, 15: return same("computeIfAbsent " + key, ours, java, m -> m.computeIfAbsent(key, Made.function(k -> {
                m.containsKey(other);
                return value;
            })));
            case 16: return same("computeIfPresent " + key, ours, java, m -> m.computeIfPresent(key, Made.biFunction((k, v) -> {
                m.containsKey(other);
                return next;
            })));
            case 17, 18: return same("compute " + key, ours, java, m -> m.compute(key, Made.biFunction((k, v) -> {
                m.containsKey(other);
                return v == null ? value : next;
            })));
            case 19: return same("merge " + key + " " + value, ours, java, m -> m.merge(key, value, Made.biFunction((a, b) -> {
                m.containsKey(other);
                return next == null ? null : a + "+";
            })));
            case 20: return same("replaceAll", ours, java, m -> {
                m.replaceAll(Made.biFunction((k, v) -> v == null ? k : v));
                return null;
            });
            case 21: return random.nextInt(3) > 0 ? "" : same("clear", ours, java, m -> {
                m.clear();
                return null;
            });
            case 22: return isSame ? same("putAll itself", ours, java, m -> {
                m.putAll(m);
                return null;
            }) : same("putAll", ours, java, m -> {
                m.putAll(m == ours ? mapOf(new ScriptHashMap<>(values), some) : mapOf(new LinkedHashMap<>(), some));
                return null;
            });
            case 23: return same("equals", ours, java, m -> {
                Map<Object, Object> copy = m == ours ? new ScriptHashMap<>(values) : new LinkedHashMap<>();
                copy.putAll(m);
                List<Object> results = new ArrayList<>(List.of(m.equals(copy), copy.equals(m), m.keySet().equals(copy.keySet()), m.entrySet().equals(copy.entrySet()), m.values().equals(copy.values()), m.values().equals(m.values())));
                copy.put(key, value);
                Collections.addAll(results, m.equals(copy), copy.equals(m), m.keySet().equals(copy.keySet()), m.entrySet().equals(copy.entrySet()));
                return results;
            });
            case 24: return part("removeAll", ours, java, random, some, isSame, Collection::removeAll);
            case 25: return part("retainAll", ours, java, random, some, true, Collection::retainAll);
            case 26: return part("containsAll", ours, java, random, some, isSame, Collection::containsAll);
            case 27: return part("addAll", ours, java, random, some.length == 0 ? new Object[] {key} : some, false, Collection::addAll);
            case 28: return part("removeIf", ours, java, random, some, isSame, (c, a) -> c.removeIf(Made.predicate(e -> e != null && e.equals(key))));
            case 29: return part("contains and remove " + value, ours, java, random, some, isSame, (c, a) -> Arrays.asList(c.contains(value), c.remove(value), c.contains(null)));
            case 30: return same("entries", ours, java, m -> entries(m, key, value));
            case 31: return part("loop", ours, java, random, some, isSame, (c, a) -> loop(c, key));
            case 32: return same("setValue in forEach", ours, java, m -> {
                m.entrySet().forEach(Made.consumer(e -> {if (e.getKey() != null) {e.setValue(next);}}));
                return null;
            });
            default: return ours instanceof ScriptTreeMap ? tree(random, key, (ScriptTreeMap<Object, Object>) ours, (TreeMap<Object, Object>) java) : "";
        }
    }

    private static Map<Object, Object> mapOf(Map<Object, Object> map, Object[] keys) {
        for (Object key : keys) {map.put(key, String.valueOf(key));}
        return map;
    }

    /** A call on the keys, values or entries. */
    private String part(String call, Map<Object, Object> ours, Map<Object, Object> java, Random random, Object[] some, boolean isWithOwn, BiFunction<Collection<Object>, Collection<Object>, Object> code) {
        int which = random.nextInt(3);
        return same(call + " of part " + which, ours, java, m -> {
            Collection<Object> part     = cast(which == 0 ? m.keySet() : which == 1 ? m.values() : m.entrySet());
            List<Object>       argument = new ArrayList<>(Arrays.asList(some));
            if (isWithOwn && !m.isEmpty()) {argument.add(part.iterator().next());}
            return code.apply(part, m == ours ? new ScriptArrayList<>(values, argument.toArray(), argument.size()) : argument);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object object) {
        return (T) object;
    }

    private static Object loop(Collection<Object> collection, Object removed) {
        List<Object> seen = new ArrayList<>();
        for (Iterator<Object> all = collection.iterator(); all.hasNext(); ) {
            Object next = all.next();
            seen.add(String.valueOf(next));
            if (next != null && next.equals(removed)) {
                all.remove();
                seen.add(ValuesTest.outcome(() -> {
                    all.remove();
                    return null;
                }));
            }
        }
        return seen;
    }

    private static Object entries(Map<Object, Object> map, Object key, Object value) {
        List<Object>                    results = new ArrayList<>();
        List<Map.Entry<Object, Object>> entries = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : map.entrySet()) {
            results.add(Arrays.asList(entry.getKey(), entry.getValue(), entry.hashCode(), entry.toString(), entry.equals(entry), map.entrySet().contains(entry)));
            if (entry.getKey() != null && entry.getKey().equals(key)) {results.add(ValuesTest.outcome(() -> entry.setValue(value)));}
            entries.add(entry);
        }
        for (int i = 1; i < entries.size(); i++) {results.add(entries.get(i).equals(entries.get(i - 1)));}
        if (!entries.isEmpty()) {results.add(ValuesTest.outcome(() -> map.entrySet().remove(entries.get(entries.size() / 2))));}
        return results;
    }

    private String tree(Random random, Object key, ScriptTreeMap<Object, Object> ours, TreeMap<Object, Object> java) {
        boolean isPolled = random.nextInt(4) == 0;
        Object  left     = plain(outcomes(ours::firstKey, ours::lastKey, ours::firstEntry, ours::lastEntry, () -> ours.lowerKey(key), () -> ours.floorKey(key), () -> ours.ceilingKey(key),
                                             () -> ours.higherKey(key), () -> ours.lowerEntry(key), () -> ours.floorEntry(key), () -> ours.ceilingEntry(key), () -> ours.higherEntry(key),
                                             () -> ours.firstEntry().setValue(1), () -> isPolled ? ours.pollFirstEntry() : null, () -> isPolled ? ours.pollLastEntry() : null));
        Object  right    = plain(outcomes(java::firstKey, java::lastKey, java::firstEntry, java::lastEntry, () -> java.lowerKey(key), () -> java.floorKey(key), () -> java.ceilingKey(key),
                                             () -> java.higherKey(key), () -> java.lowerEntry(key), () -> java.floorEntry(key), () -> java.ceilingEntry(key), () -> java.higherEntry(key),
                                             () -> java.firstEntry().setValue(1), () -> isPolled ? java.pollFirstEntry() : null, () -> isPolled ? java.pollLastEntry() : null));
        return check("tree " + key, left, right);
    }

    private <T> String same(String call, T ours, T java, Function<T, Object> code) {
        return check(call, plain(ValuesTest.outcome(() -> code.apply(ours))), plain(ValuesTest.outcome(() -> code.apply(java))));
    }

    /** Entries and collections of ours are never equal to those of the JDK, so what is in them is compared. */
    private static Object plain(Object outcome) {
        if (outcome instanceof Map.Entry<?, ?> entry) {return Arrays.asList("entry", plain(entry.getKey()), plain(entry.getValue()));}
        return outcome instanceof Collection<?> collection ? Arrays.asList(Arrays.stream(collection.toArray()).map(MapsLikeJavaTest::plain).toArray()) : outcome;
    }

    @Test
    void setsBehaveAsInJava() {
        for (int seed = 0; seed < SEEDS; seed++) {
            Random      random = new Random(seed);
            Set<Object> ours   = new ScriptHashSet<>(values);
            Set<Object> java   = new LinkedHashSet<>();
            for (int i = 0; i < 100; i++) {
                Object   element = POOL[random.nextInt(POOL.length)];
                Object[] some    = some(random, 5);
                String   call;
                switch (random.nextInt(10)) {
                    case 0, 1, 2, 3: call = same("add " + element, ours, java, s -> s.add(element)); break;
                    case 4: call = same("remove " + element, ours, java, s -> s.remove(element)); break;
                    case 5: call = same("addAll", ours, java, s -> s.addAll(argument(s == ours, some))); break;
                    case 6: call = same("removeAll", ours, java, s -> s.removeAll(argument(s == ours, some))); break;
                    case 7: call = same("retainAll", ours, java, s -> random.nextInt() == 0 || s.retainAll(argument(s == ours, POOL.clone()))); break;
                    case 8: call = same("equals", ours, java, s -> {
                        Set<Object> copy = s == ours ? new ScriptLinkedHashSet<>(values) : new LinkedHashSet<>();
                        copy.addAll(s);
                        boolean isEqual = s.equals(copy);
                        copy.add(element);
                        return Arrays.asList(isEqual, s.equals(copy), s.containsAll(copy), copy.containsAll(s));
                    }); break;
                    default: call = same("loop", ours, java, s -> loop(s, element));
                }
                for (Function<Set<Object>, Object> content : List.<Function<Set<Object>, Object>>of(s -> Arrays.asList(s.toArray()), Set::hashCode, Set::toString, Set::size)) {
                    assertThat(content.apply(ours)).as(call).isEqualTo(content.apply(java));
                }
            }
        }
    }

    private Collection<Object> argument(boolean isOurs, Object[] elements) {
        return isOurs ? new ScriptArrayList<>(values, elements, elements.length) : Arrays.asList(elements);
    }

    @Test
    void dequesBehaveAsInJava() {
        List<Function<Deque<Object>, Object>> calls = List.of(Deque::pollFirst, Deque::pollLast, Deque::removeFirst, Deque::removeLast, Deque::peekFirst, Deque::peekLast, Deque::getFirst, Deque::getLast,
                                                              Deque::poll, Deque::peek, Deque::element, Deque::pop, Deque::remove, Deque::size);
        for (int seed = 0; seed < SEEDS; seed++) {
            Random        random = new Random(seed);
            Deque<Object> ours   = new ScriptDeque<>(values);
            Deque<Object> java   = new ArrayDeque<>();
            for (int i = 0; i < 200; i++) {
                Object   element = POOL[random.nextInt(POOL.length)];
                Object[] some    = Arrays.stream(some(random, 5)).filter(e -> e != null).toArray();
                String   call;
                switch (random.nextInt(18)) {
                    case 0, 1: call = same("addFirst " + element, ours, java, run(d -> d.addFirst(element))); break;
                    case 2, 3: call = same("addLast " + element, ours, java, run(d -> d.addLast(element))); break;
                    case 4: call = same("offer " + element, ours, java, d -> Arrays.asList(d.offer(element), d.offerFirst(element), d.offerLast(element), d.add(element))); break;
                    case 5: call = same("push " + element, ours, java, run(d -> d.push(element))); break;
                    case 6: call = same("contains " + element, ours, java, d -> d.contains(element)); break;
                    case 7: call = same("removeFirstOccurrence " + element, ours, java, d -> d.removeFirstOccurrence(element)); break;
                    case 8: call = same("removeLastOccurrence " + element, ours, java, d -> d.removeLastOccurrence(element)); break;
                    case 9: call = same("addAll", ours, java, d -> d.addAll(argument(d == ours, some))); break;
                    case 10: call = same("removeAll", ours, java, d -> d.removeAll(argument(d == ours, some))); break;
                    case 11: call = same("retainAll", ours, java, d -> d.retainAll(argument(d == ours, Arrays.copyOf(POOL, 9)))); break;
                    case 12: call = same("removeIf", ours, java, d -> d.removeIf(Made.predicate(e -> e.equals(element)))); break;
                    case 13: call = same("loop", ours, java, d -> loop(d, element)); break;
                    case 14: call = same("descending", ours, java, d -> {
                        List<Object> seen = new ArrayList<>();
                        for (Iterator<Object> all = d.descendingIterator(); all.hasNext(); ) {
                            Object next = all.next();
                            seen.add(next);
                            if (next.equals(element)) {all.remove();}
                        }
                        return seen;
                    }); break;
                    default: call = same("one end", ours, java, calls.get(random.nextInt(calls.size())));
                }
                assertThat(ours.toArray()).as(call).isEqualTo(java.toArray());
                assertThat(ours.toString()).as(call).isEqualTo(java.toString());
                assertThat(ours).hasSameSizeAs(java);
            }
            same("clear", ours, java, run(Deque::clear));
            assertThat(ours).isEmpty();
        }
    }

    private static Function<Deque<Object>, Object> run(java.util.function.Consumer<Deque<Object>> code) {
        return d -> {
            code.accept(d);
            return null;
        };
    }

    /** The place that a search has found counts, not one that a second search would find. */
    @Test
    void aKeyOfATreeCanChange() {
        List<BiFunction<Map<Object, Object>, List<Collection<Object>>, Object>> calls = List.of(
                (m, keys) -> m.values().remove("v1"), (m, keys) -> m.values().remove("v2"), (m, keys) -> m.values().removeIf(Made.predicate("v1"::equals)), (m, keys) -> m.remove(keys.get(0)),
                (m, keys) -> m.put(keys.get(0), "new"), (m, keys) -> m.keySet().remove(keys.get(2)), (m, keys) -> m.entrySet().remove(m.entrySet().iterator().next()),
                (m, keys) -> m.compute(keys.get(3), Made.biFunction((k, v) -> {
                    keys.get(3).add("x");
                    m.containsKey(keys.get(1));
                    return "new";
                })),
                (m, keys) -> m.compute(keys.get(1), Made.biFunction((k, v) -> {
                    keys.get(1).add("x");
                    keys.get(1).add("x");
                    m.containsKey(keys.get(0));
                    return null;
                })));
        for (int grows = 0; grows < 6; grows++) {
            for (BiFunction<Map<Object, Object>, List<Collection<Object>>, Object> call : calls) {
                List<Object> results = new ArrayList<>();
                for (boolean isOurs : new boolean[] {true, false}) {
                    Comparator<Object>  bySize = Made.comparator(Comparator.comparing(c -> ((Collection<?>) c).size()));
                    Map<Object, Object> map    = isOurs ? new ScriptTreeMap<>(values, bySize) : new TreeMap<>(bySize);
                    List<Collection<Object>> keys = new ArrayList<>();
                    for (int size : new int[] {1, 2, 3, 0}) {
                        Collection<Object> key = isOurs ? new ScriptArrayList<>(values) : new ArrayList<>();
                        for (int i = 0; i < size; i++) {key.add(i);}
                        keys.add(key);
                        if (size > 0) {map.put(key, "v" + size);}
                    }
                    for (int i = 0; i < grows; i++) {keys.get(0).add("y");}
                    results.add(Arrays.asList(ValuesTest.outcome(() -> plain(call.apply(map, keys))), map.toString(), map.size()));
                }
                assertThat(results.get(0)).as("call %s after %s", calls.indexOf(call), grows).isEqualTo(results.get(1));
            }
        }
    }

    /** A comparator that gives any answer does no harm, and the trees stay the same. */
    @Test
    void anOrderThatIsNone() {
        for (int seed = 0; seed < SEEDS; seed++) {
            List<Random>        random = List.of(new Random(seed), new Random(seed), new Random(seed));
            Map<Object, Object> ours   = new ScriptTreeMap<>(values, Made.comparator((a, b) -> random.get(0).nextInt(3) - 1));
            Map<Object, Object> java   = new TreeMap<>((a, b) -> random.get(1).nextInt(3) - 1);
            for (int i = 0; i < 30; i++) {
                int key = i;
                // the JDK compares a first key with itself, ours after a search that compared nothing: the same number of answers
                same("put", ours, java, m -> m.put(key, key));
                if (random.get(2).nextInt(3) == 0) {same("remove", ours, java, m -> m.remove(key - 1));}
                assertThat(ours.toString()).isEqualTo(java.toString());
                assertThat(ours).hasSameSizeAs(java);
            }
        }
    }

    /** As in Java, a key that is changed after it was put in is not found any more. */
    @Test
    void aKeyCanChange() {
        List<Supplier<Object>> results = new ArrayList<>();
        for (boolean isOurs : new boolean[] {true, false}) {
            Map<Object, Object> map = isOurs ? new ScriptHashMap<>(values) : new LinkedHashMap<>();
            Collection<Object>  key = isOurs ? new ScriptArrayList<>(values) : new ArrayList<>();
            map.put(key, 1);
            key.add("a");
            List<Object> seen = new ArrayList<>(Arrays.asList(map.get(key), map.remove(key), map.put(key, 2), map.size(), map.get(key), map.toString(), map.hashCode()));
            for (Object ignored : map.keySet()) {seen.add(map.containsKey(key));}
            Iterator<Object> all = map.keySet().iterator();
            all.next();
            all.remove();
            Collections.addAll(seen, map.size(), map.get(key));
            results.add(() -> seen);
        }
        assertThat(results.get(0).get()).isEqualTo(results.get(1).get());
    }
}
