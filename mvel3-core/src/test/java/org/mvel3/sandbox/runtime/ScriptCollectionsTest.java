package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The static methods and constructors, compared with the JDK. */
@Timeout(60)
class ScriptCollectionsTest extends LikeJava {

    private static Object outcome(Callable<Object> code) {
        try {
            Object result = code.call();
            return result instanceof Collection<?> || result instanceof Map<?, ?> || result instanceof Map.Entry<?, ?> ? result.toString() : result;
        } catch (Exception e) {
            return e.getClass();
        }
    }

    private static void same(String call, Callable<Object> ours, Callable<Object> java) {
        assertThat(kind(outcome(ours))).as(call).isEqualTo(kind(outcome(java)));
    }

    private ScriptArrayList<Object> list(Object... elements) {
        return new ScriptArrayList<>(values, elements.clone(), elements.length);
    }

    /** Keeps the order, where that of Java is a random one. */
    private static Set<Object> strictSet(Object... elements) {
        Set.of(elements);
        return new LinkedHashSet<>(Arrays.asList(elements));
    }

    @Test
    void whatIsMadeIsAsInJava() {
        Random random = new Random(1);
        for (int i = 0; i < 20 * SEEDS; i++) {
            Object[]     some = some(random, 4);
            List<Object> java = new ArrayList<>(Arrays.asList(some));
            List<Object> ours = list(some);
            String       call = java.toString();
            same(call, () -> ScriptCollections.newArrayList(values, ours), () -> new ArrayList<>(java));
            same(call, () -> ScriptCollections.newArrayDeque(values, ours), () -> new ArrayDeque<>(java));
            same(call, () -> ScriptCollections.newHashSet(values, ours), () -> new LinkedHashSet<>(java));
            same(call, () -> ScriptCollections.newLinkedHashSet(values, ours), () -> new LinkedHashSet<>(java));
            same(call, () -> ScriptCollections.listOf(values, some), () -> List.of(some));
            same(call, () -> ScriptCollections.listCopyOf(values, ours), () -> List.copyOf(java));
            same(call, () -> ScriptCollections.setOf(values, some), () -> strictSet(some));
            same(call, () -> ScriptCollections.setCopyOf(values, ours), () -> {
                Set.copyOf(java);
                return new LinkedHashSet<>(java);
            });
            same(call, () -> ScriptCollections.asList(values, some), () -> Arrays.asList(some));

            Object[] pairs = {pick(random), pick(random), pick(random), pick(random)};
            same(Arrays.toString(pairs), () -> ScriptCollections.mapOf(values, pairs), () -> {
                Map.of(pairs[0], pairs[1], pairs[2], pairs[3]);
                return map(pairs);
            });
            same(Arrays.toString(pairs), () -> ScriptCollections.mapOfEntries(values, ScriptCollections.mapEntry(values, pairs[0], pairs[1]), ScriptCollections.mapEntry(values, pairs[2], pairs[3])), () -> {
                Map.of(pairs[0], pairs[1], pairs[2], pairs[3]);
                return map(pairs);
            });
            same("entry", () -> ScriptCollections.mapEntry(values, pairs[0], pairs[1]), () -> Map.entry(pairs[0], pairs[1]));
            Map<Object, Object> ourMap = new FixedMap<>(values, pairs, false, false);
            same("copy of map", () -> ScriptCollections.mapCopyOf(values, ourMap), () -> {
                Map.copyOf(map(pairs));
                return map(pairs);
            });
            same("new HashMap", () -> ScriptCollections.newHashMap(values, ourMap), () -> map(pairs));
            same("new LinkedHashMap", () -> ScriptCollections.newLinkedHashMap(values, ourMap), () -> map(pairs));
            same("new TreeMap", () -> ScriptCollections.newTreeMap(values, ourMap), () -> new TreeMap<>(map(pairs)));
            same("copy of entry", () -> ScriptCollections.entryCopyOf(values, ourMap.entrySet().iterator().next()), () -> Map.Entry.copyOf(map(pairs).entrySet().iterator().next()));
            same("singletons", () -> ScriptCollections.singleton(values, pairs[0]), () -> Collections.singleton(pairs[0]));
            same("singletons", () -> ScriptCollections.singletonList(values, pairs[0]), () -> Collections.singletonList(pairs[0]));
            same("singletons", () -> ScriptCollections.singletonMap(values, pairs[0], pairs[1]), () -> Collections.singletonMap(pairs[0], pairs[1]));
            int number = random.nextInt(6) - 2;
            same("nCopies", () -> ScriptCollections.nCopies(values, number, pairs[0]), () -> Collections.nCopies(number, pairs[0]));
            same("capacity", () -> ScriptCollections.newArrayList(values, number), () -> new ArrayList<>(number));
            same("capacity", () -> ScriptCollections.newArrayDeque(values, number), () -> new ArrayDeque<>(number));
            same("capacity", () -> ScriptCollections.newHashSet(values, number), () -> new HashSet<>(number));
            same("capacity", () -> ScriptCollections.newLinkedHashSet(values, number), () -> new LinkedHashSet<>(number));
            same("capacity", () -> ScriptCollections.newHashMap(values, number), () -> new HashMap<>(number));
            same("capacity", () -> ScriptCollections.newLinkedHashMap(values, number), () -> new LinkedHashMap<>(number));
        }
    }

    private static Object pick(Random random) {
        return POOL[random.nextInt(POOL.length)];
    }

    private static Map<Object, Object> map(Object[] pairs) {
        Map<Object, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {result.put(pairs[i], pairs[i + 1]);}
        return result;
    }

    @Test
    void whatCollectionsDoesIsAsInJava() {
        Random random = new Random(2);
        for (int i = 0; i < 20 * SEEDS; i++) {
            boolean      isNumbers = random.nextBoolean();
            Object[]     some      = isNumbers ? random.ints(random.nextInt(5), 0, 4).boxed().toArray() : some(random, 4);
            Object[]     more      = some(random, 4);
            Object       one       = pick(random);
            List<Object> java      = new ArrayList<>(Arrays.asList(some));
            List<Object> ours      = list(some);
            List<Object> host      = new LinkedList<>(java);
            List<Object> view      = ScriptMap.cast(new Boundary(values, 20).enterToChange(host));
            for (List<Object> list : List.of(ours, view)) {
                List<Object> expected = new ArrayList<>(java);
                same("min", () -> ScriptCollections.min(values, list), () -> Collections.min(ScriptMap.<Collection<Integer>>cast(java)));
                same("max", () -> ScriptCollections.max(values, list), () -> Collections.max(ScriptMap.<Collection<Integer>>cast(java)));
                Comparator<Object> byText = Made.comparator(Comparator.comparing(String::valueOf));
                same("min", () -> ScriptCollections.min(values, list, byText), () -> Collections.min(java, byText));
                same("max", () -> ScriptCollections.max(values, list, byText), () -> Collections.max(java, byText));
                same("frequency", () -> ScriptCollections.frequency(values, list, one), () -> Collections.frequency(java, one));
                same("addAll", () -> ScriptCollections.addAll(values, list, more), () -> Collections.addAll(expected, more));
                ScriptCollections.reverse(values, list);
                Collections.reverse(expected);
                assertThat(list.toString()).isEqualTo(expected.toString());
                ScriptCollections.sort(values, list, byText);
                Collections.sort(expected, byText);
                assertThat(list.toString()).isEqualTo(expected.toString());
                if (isNumbers && more.length == 0) {
                    ScriptCollections.sort(values, list);
                    Collections.sort(ScriptMap.<List<Integer>>cast(expected));
                    assertThat(list.toString()).isEqualTo(expected.toString());
                }
            }
            assertThat(host.toString()).isEqualTo(view.toString());
            List<Object> strict = ScriptCollections.listOf(values, 1, 2);
            for (Object[] pair : new Object[][] {{list(some), java}, {ScriptCollections.newHashSet(values, list(some)), new HashSet<>(java)}, {strict, List.of(1, 2)}}) {
                same("disjoint", () -> ScriptCollections.disjoint(values, (Collection<?>) pair[0], list(more)), () -> Collections.disjoint((Collection<?>) pair[1], Arrays.asList(more)));
                same("disjoint", () -> ScriptCollections.disjoint(values, list(more), (Collection<?>) pair[0]), () -> Collections.disjoint(Arrays.asList(more), (Collection<?>) pair[1]));
            }
            same("part", () -> {
                List<Object> list = list(1, 2, 3, 4);
                ScriptCollections.reverse(values, list.subList(1, 3));
                return list;
            }, () -> List.of(1, 3, 2, 4));
        }
    }

    /** Builds the same comparator in both ways, step by step, and compares pairs with both. */
    @Test
    void comparatorsAreAsInJava() {
        for (int seed = 0; seed < 20 * SEEDS; seed++) {
            Random             random = new Random(seed);
            StringBuilder      calls  = new StringBuilder();
            Comparator<Object> ours   = start(random, calls, true);
            Comparator<Object> java   = start(new Random(seed), new StringBuilder(), false);
            for (int i = random.nextInt(4); i > 0; i--) {
                int                next  = random.nextInt(9);
                long               other = random.nextLong();
                Comparator<Object> o     = start(new Random(other), calls.append(" then ").append(next).append(' '), true);
                Comparator<Object> j     = start(new Random(other), new StringBuilder(), false);
                switch (next) {
                    case 0:
                        ours = ScriptComparators.reversed(values, ours);
                        java = java.reversed();
                        break;
                    case 1:
                        ours = ScriptComparators.thenComparing(values, ours, o);
                        java = java.thenComparing(j);
                        break;
                    case 2:
                        ours = ScriptComparators.nullsFirst(values, ours);
                        java = Comparator.nullsFirst(java);
                        break;
                    case 3:
                        ours = ScriptComparators.nullsLast(values, ours);
                        java = Comparator.nullsLast(java);
                        break;
                    case 4:
                        ours = ScriptComparators.thenComparing(values, ours, Made.function(String::valueOf), ScriptMap.<Comparator<String>>cast(o));
                        java = java.thenComparing(String::valueOf, ScriptMap.<Comparator<String>>cast(j));
                        break;
                    case 5:
                        ours = ScriptComparators.thenComparing(values, ours, Made.function(String::valueOf));
                        java = java.thenComparing(String::valueOf);
                        break;
                    case 6:
                        ours = ScriptComparators.thenComparingInt(values, ours, Made.toInt(Object::hashCode));
                        java = java.thenComparingInt(Object::hashCode);
                        break;
                    case 7:
                        ours = ScriptComparators.thenComparingLong(values, ours, Made.toLong(Object::hashCode));
                        java = java.thenComparingLong(Object::hashCode);
                        break;
                    default:
                        ours = ScriptComparators.thenComparingDouble(values, ours, Made.toDouble(Object::hashCode));
                        java = java.thenComparingDouble(Object::hashCode);
                }
            }
            Comparator<Object> a = ours;
            Comparator<Object> b = java;
            for (int i = 0; i < 20; i++) {
                Object left  = pick(random);
                Object right = pick(random);
                same(calls + ": " + left + ", " + right, () -> Integer.signum(a.compare(left, right)), () -> Integer.signum(b.compare(left, right)));
            }
        }
    }

    private Comparator<Object> start(Random random, StringBuilder calls, boolean isOurs) {
        int which = random.nextInt(9);
        calls.append(which);
        switch (which) {
            case 0: return isOurs ? ScriptComparators.naturalOrder(values) : cast(Comparator.naturalOrder());
            case 1: return isOurs ? ScriptComparators.reverseOrder(values) : Collections.reverseOrder();
            case 2: return isOurs ? ScriptComparators.reverseOrder(values, null) : Collections.reverseOrder(null);
            case 3: return isOurs ? ScriptComparators.nullsFirst(values, null) : Comparator.nullsFirst(null);
            case 4: return isOurs ? ScriptComparators.comparing(values, Made.function(String::valueOf)) : Comparator.comparing(String::valueOf);
            case 5: return isOurs ? ScriptComparators.comparing(values, Made.function(String::valueOf), ScriptComparators.reverseOrder(values)) : Comparator.comparing(String::valueOf, Comparator.reverseOrder());
            case 6: return isOurs ? ScriptComparators.comparingInt(values, Made.toInt(Object::hashCode)) : Comparator.comparingInt(Object::hashCode);
            case 7: return isOurs ? ScriptComparators.comparingDouble(values, Made.toDouble(o -> ((Number) o).doubleValue())) : Comparator.comparingDouble(o -> ((Number) o).doubleValue());
            default: return Made.comparator((l, r) -> String.valueOf(l).length() - String.valueOf(r).length());
        }
    }

    private static Comparator<Object> cast(Object comparator) {
        return ScriptMap.cast(comparator);
    }

    @Test
    void entriesAreComparedAsInJava() {
        Object[]                  pairs = {"b", 1, "a", 3, "c", 2};
        List<Map.Entry<?, ?>>     java  = new ArrayList<>(map(pairs).entrySet());
        List<Object>              ours  = list(new FixedMap<>(values, pairs, true, true).entrySet().toArray());
        Comparator<Integer>       down  = Made.comparator(Comparator.<Integer>reverseOrder());
        ScriptCollections.sort(values, ours, ScriptComparators.comparingByKey(values));
        java.sort(ScriptMap.cast(Map.Entry.<String, Object>comparingByKey()));
        assertThat(ours.toString()).isEqualTo(java.toString());
        ScriptCollections.sort(values, ours, ScriptComparators.comparingByValue(values));
        java.sort(ScriptMap.cast(Map.Entry.<Object, Integer>comparingByValue()));
        assertThat(ours.toString()).isEqualTo(java.toString());
        ScriptCollections.sort(values, ours, ScriptComparators.comparingByValue(values, down));
        java.sort(ScriptMap.cast(Map.Entry.<Object, Integer>comparingByValue(down)));
        assertThat(ours.toString()).isEqualTo(java.toString());
        assertThatThrownBy(() -> ScriptComparators.comparingByKey(values).compare(null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ScriptComparators.comparingByKey(values).compare(1, 2)).isInstanceOf(ClassCastException.class);
    }

    @Test
    void nullIsRefusedAsInJava() {
        for (Runnable code : List.<Runnable>of(() -> ScriptComparators.comparing(values, null), () -> ScriptComparators.comparing(values, Made.function(x -> x), null), () -> ScriptComparators.comparingInt(values, null),
                                               () -> ScriptComparators.reversed(values, null), () -> ScriptComparators.thenComparing(values, Made.comparator((l, r) -> 0), (Comparator<Object>) null),
                                               () -> ScriptComparators.comparingByKey(values, null), () -> ScriptCollections.newArrayList(values, null), () -> ScriptCollections.newHashMap(values, null),
                                               () -> ScriptCollections.listOf(values, (Object[]) null), () -> ScriptCollections.asList(values, null), () -> ScriptCollections.mapOfEntries(values, (Object) null),
                                               () -> ScriptCollections.entryCopyOf(values, null), () -> ScriptCollections.sort(values, null), () -> ScriptCollections.min(values, null),
                                               () -> ScriptCollections.frequency(values, null, 1), () -> ScriptCollections.addAll(values, null, 1), () -> ScriptCollections.disjoint(values, null, list()))) {
            assertThatThrownBy(code::run).isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    void anArrayIsCopiedExceptByAsList() {
        Object[]     array = {1, 2};
        List<Object> of    = ScriptCollections.listOf(values, array);
        List<Object> added = list();
        List<Object> as    = ScriptCollections.asList(values, array);
        ScriptCollections.addAll(values, added, array);
        array[0] = 9;
        assertThat(of.get(0)).isEqualTo(1);
        assertThat(added.get(0)).isEqualTo(1);
        assertThat(as.get(0)).isEqualTo(9);
        as.set(1, 8);
        assertThat(array[1]).isEqualTo(8);
        assertThatThrownBy(() -> ScriptCollections.<Object>asList(values, new String[] {"a"}).set(0, 1)).isInstanceOf(ArrayStoreException.class);
    }

    /** Each of them would not end in Java, or not for a long time. */
    @Test
    void nothingGoesOnForLong() {
        for (BiFunction<Values, Comparator<Object>, Comparator<Object>> twice : List.<BiFunction<Values, Comparator<Object>, Comparator<Object>>>of(
                (v, c) -> ScriptComparators.thenComparing(v, c, c), (v, c) -> ScriptComparators.thenComparing(v, ScriptComparators.nullsLast(v, c), c), (v, c) -> ScriptComparators.thenComparing(v, c, Made.function(x -> x), c))) {
            Values             own   = ValuesTest.values(Limits.DEFAULT);
            Comparator<Object> order = Made.comparator((l, r) -> 0);
            for (int i = 0; i < 33; i++) {order = twice.apply(own, order);}
            Comparator<Object> last = order;
            assertThatThrownBy(() -> last.compare(1, 1)).isInstanceOf(LimitReached.class);
        }
        for (BiFunction<Values, Comparator<Object>, Comparator<Object>> deeper : List.<BiFunction<Values, Comparator<Object>, Comparator<Object>>>of(
                (v, c) -> ScriptComparators.reversed(v, Made.comparator((l, r) -> c.compare(l, r))), ScriptComparators::nullsFirst, (v, c) -> ScriptComparators.comparing(v, Made.function(x -> x), c), (v, c) -> ScriptComparators.thenComparing(v, c, c))) {
            Values             own   = ValuesTest.values(Limits.DEFAULT.withSteps(Long.MAX_VALUE));
            Comparator<Object> order = Made.comparator((l, r) -> 1);
            for (int i = 0; i < 100_000; i++) {order = deeper.apply(own, order);}
            Comparator<Object> last = order;
            MeterTest.assertOver(Limit.DEPTH, () -> last.compare(1, 2));
        }
        for (BiFunction<Values, Comparator<Object>, Comparator<Object>> code : List.<BiFunction<Values, Comparator<Object>, Comparator<Object>>>of(ScriptComparators::reversed, (v, c) -> ScriptComparators.thenComparing(v, c, c))) {
            Values             own   = ValuesTest.values(Limits.DEFAULT);
            Comparator<Object> order = ScriptComparators.naturalOrder(own);
            for (int i = 0; i < 100_000; i++) {order = ScriptComparators.nullsLast(own, order);}
            Comparator<Object> last = order;
            MeterTest.assertOver(Limit.DEPTH, () -> code.apply(own, last));
        }
        MeterTest.assertOver(Limit.MEMORY, () -> ScriptCollections.nCopies(ValuesTest.values(Limits.DEFAULT), 1_000_000_000, 1));
        for (Function<Values, Object> code : List.<Function<Values, Object>>of(
                v -> {while (true) {ScriptCollections.newTreeMap(v);}}, v -> {while (true) {ScriptCollections.emptyMap(v);}}, v -> {while (true) {ScriptComparators.naturalOrder(v);}}, v -> {while (true) {ScriptCollections.emptyList(v);}})) {
            assertThatThrownBy(() -> code.apply(ValuesTest.values(Limits.DEFAULT))).isInstanceOf(LimitReached.class);
        }
        Values       own  = ValuesTest.values(Limits.DEFAULT);
        List<Object> many = ScriptCollections.nCopies(own, 10_000, 1);
        assertThatThrownBy(() -> {while (true) {ScriptCollections.min(own, many);}}).isInstanceOf(LimitReached.class);
    }

    /** No {@code compareTo} or {@code equals} of the host without a grant. */
    @Test
    void codeOfTheHostIsNotRun() {
        Object             left  = new ValuesTest.Host("a");
        Object             right = new ValuesTest.Host("b");
        List<Object>       both  = list(left, right);
        Comparator<Object> up    = ScriptComparators.naturalOrder(values);
        for (Runnable code : List.<Runnable>of(() -> up.compare(left, right), () -> ScriptComparators.reversed(values, up).compare(left, right), () -> ScriptComparators.comparing(values, Made.function(x -> x)).compare(left, right),
                                               () -> ScriptCollections.min(values, both), () -> ScriptCollections.sort(values, both), () -> ScriptCollections.frequency(values, both, new ValuesTest.Host("a")),
                                               () -> ScriptCollections.setOf(values, left, right), () -> ScriptCollections.disjoint(values, both, list(new ValuesTest.Host("c"))))) {
            assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
        }
        for (Runnable code : List.<Runnable>of(() -> ScriptCollections.newArrayList(values, new ArrayList<>()), () -> ScriptCollections.newHashMap(values, new HashMap<>()), () -> ScriptCollections.sort(values, new ArrayList<>()),
                                               () -> ScriptCollections.min(values, List.of(1)), () -> ScriptCollections.addAll(values, new ArrayList<>(), 1), () -> ScriptCollections.reverse(values, new ArrayList<>()))) {
            assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
        }
    }

    @Test
    void whatIsReadCannotBeChangedMeanwhile() {
        List<Object> list = list(1, 2, 3);
        assertThatThrownBy(() -> ScriptCollections.min(values, list, Made.comparator((l, r) -> list.remove(0).hashCode()))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ScriptCollections.sort(values, list, Made.comparator((l, r) -> list.remove(0).hashCode()))).isInstanceOf(IllegalStateException.class);
        list.add(4);
        assertThat(list.toString()).isEqualTo("[1, 2, 3, 4]");
    }

    @Test
    void reversingKeepsTheObjectsOfTheHost() {
        List<Object> one  = new ArrayList<>(List.of(1));
        List<Object> two  = new ArrayList<>(List.of(2));
        List<Object> host = new ArrayList<>(List.of(one, two));
        Boundary     in   = new Boundary(values, 20);
        ScriptCollections.reverse(values, ScriptMap.<List<Object>>cast(in.enterToChange(host)));
        assertThat(host.get(0)).isSameAs(two);
        assertThat(host.get(1)).isSameAs(one);
        assertThatThrownBy(() -> ScriptCollections.reverse(values, ScriptMap.<List<Object>>cast(in.enter(host)))).isInstanceOf(UnsupportedOperationException.class);
        assertThat(in.result(ScriptCollections.newTreeMap(values, ScriptComparators.naturalOrder(values)))).isExactlyInstanceOf(TreeMap.class);
    }
}
