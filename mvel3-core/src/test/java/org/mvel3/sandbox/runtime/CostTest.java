package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What each operation charges, with 10 and with 1,000 elements. These numbers decide which script is stopped, so they are the same on each JDK, and a change of one should be on purpose.
 * That a step never stands for more than a microsecond was measured by hand; the plan for the collections says how.
 */
class CostTest {

    private Boundary boundary;

    private Values values() {
        return boundary.values;
    }

    private static Object[] numbers(int n) {
        Object[] result = new Object[n];
        for (int i = 0; i < n; i++) {result[i] = i * 7919 % 1009;} // no two are the same, in no order
        return result;
    }

    private List<Object> own(int n) {
        return ScriptCollections.newArrayList(values(), ScriptCollections.listOf(values(), numbers(n)));
    }

    private static <M extends Map<Object, Object>> M filled(M map, int n) {
        for (Object key : numbers(n)) {map.put(key, 1);}
        return map;
    }

    private <T> T change(Object host) {
        return ScriptMap.cast(boundary.enterToChange(host));
    }

    private interface Make<T> {
        T of(CostTest test, int n);
    }

    private static <T> String cost(String name, Make<T> make, Consumer<T> code) {
        StringBuilder result = new StringBuilder(name).append(':');
        for (int n : new int[] {10, 1000}) {
            CostTest test   = new CostTest();
            test.boundary = new Boundary(new Values(Meter.open(Limits.DEFAULT), Others.REFUSE), 20);
            T        target = make.of(test, n);
            long     before = test.boundary.meter.steps();
            code.accept(target);
            result.append(' ').append(test.boundary.meter.steps() - before);
        }
        return result.toString();
    }

    private static List<String> lists(String name, Make<List<Object>> make) {
        return List.of(cost(name + " get", make, l -> l.get(5)), cost(name + " loop", make, l -> {
                           for (Object element : l) {assertThat(element).isNotNull();}
                       }), cost(name + " contains", make, l -> l.contains(-1)), cost(name + " add", make, l -> l.add(1)), cost(name + " add first", make, l -> l.add(0, 1)), cost(name + " remove first", make, l -> l.remove(0)),
                       cost(name + " addAll", make, l -> l.addAll(l)), cost(name + " sort", make, l -> l.sort(null)), cost(name + " replaceAll", make, l -> l.replaceAll(Made.operator(e -> 1))),
                       cost(name + " removeIf", make, l -> l.removeIf(Made.predicate(e -> (Integer) e > 500))), cost(name + " hashCode", make, List::hashCode), cost(name + " toString", make, List::toString), cost(name + " clear", make, List::clear));
    }

    private static List<String> maps(String name, Make<Map<Object, Object>> make) {
        return List.of(cost(name + " get", make, m -> m.get(0)), cost(name + " put", make, m -> m.put(0, 2)), cost(name + " put new", make, m -> m.put(5000, 2)), cost(name + " remove", make, m -> m.remove(0)),
                       cost(name + " merge", make, m -> m.merge(0, 2, Made.biFunction((a, b) -> b))), cost(name + " loop", make, m -> {
                           for (Map.Entry<Object, Object> entry : m.entrySet()) {assertThat(entry.getValue()).isNotNull();}
                       }), cost(name + " containsValue", make, m -> m.containsValue(-1)), cost(name + " replaceAll", make, m -> m.replaceAll(Made.biFunction((k, v) -> 1))), cost(name + " removeIf", make, m -> m.keySet().removeIf(Made.predicate(k -> (Integer) k > 500))),
                       cost(name + " hashCode", make, Map::hashCode), cost(name + " clear", make, Map::clear));
    }

    private static List<String> streams() {
        Make<Object[]> made = (t, n) -> new Object[] {t.values(), n};
        return List.of(cost("stream count", CostTest::own, l -> l.stream().count()), cost("stream filter map toList", CostTest::own, l -> l.stream().filter(Made.predicate(e -> true)).map(Made.function(e -> e)).toList()),
                       cost("stream sorted", CostTest::own, l -> l.stream().sorted().count()), cost("stream distinct", CostTest::own, l -> l.stream().distinct().count()),
                       cost("stream findFirst", CostTest::own, l -> l.stream().findFirst()),
                       cost("stream groupingBy", made, m -> range(m).boxed().collect(ScriptCollectors.collectorsGroupingBy((Values) m[0], Made.function(e -> e % 7)))),
                       cost("stream joining", made, m -> range(m).mapToObj((java.util.function.IntFunction<String> & ScriptMade) i -> "abc").collect(ScriptCollectors.collectorsJoining((Values) m[0], ","))),
                       cost("range map sum", made, m -> range(m).map(Made.intUnaryOperator(i -> i)).sum()), cost("range sorted toArray", made, m -> range(m).sorted().toArray()),
                       cost("range flatMap", made, m -> range(m).flatMap((java.util.function.IntFunction<java.util.stream.IntStream> & ScriptMade) i -> ScriptStreams.intStreamOf((Values) m[0], i)).sum()));
    }

    private static java.util.stream.IntStream range(Object[] made) {
        return ScriptStreams.intStreamRange((Values) made[0], 0, (Integer) made[1]);
    }

    @Test
    void theStepsAreTheseOnEachJdk() {
        List<String> costs = new ArrayList<>();
        costs.addAll(lists("ArrayList", CostTest::own));
        costs.addAll(lists("host ArrayList", (t, n) -> t.change(new ArrayList<>(Arrays.asList(numbers(n))))));
        costs.addAll(lists("host LinkedList", (t, n) -> t.change(new LinkedList<>(Arrays.asList(numbers(n))))));
        costs.addAll(maps("HashMap", (t, n) -> filled(ScriptCollections.<Object, Object>newHashMap(t.values()), n)));
        costs.addAll(maps("TreeMap", (t, n) -> filled(ScriptCollections.<Object, Object>newTreeMap(t.values()), n)));
        costs.addAll(maps("host LinkedHashMap", (t, n) -> t.change(filled(new LinkedHashMap<>(), n))));
        costs.addAll(maps("host TreeMap", (t, n) -> t.change(filled(new TreeMap<>(), n))));

        costs.addAll(streams());

        assertThat(String.join("\n", costs)).isEqualTo(EXPECTED);
    }

    /** Clearing an empty map once more must not go through a large table that is left. */
    @Test
    void clearingAnEmptyMapDoesNothing() {
        boundary = new Boundary(new Values(Meter.open(Limits.DEFAULT), Others.REFUSE), 20);
        int[] cleared = {0};
        class Counts extends java.util.concurrent.ConcurrentHashMap<Object, Object> {
            private static final long serialVersionUID = 1L;

            @Override
            public void clear() {
                cleared[0]++;
                super.clear();
            }
        }
        // only the exact class can be changed, so the table is asked directly
        HostTable.OfMap<Object, Object> table = new HostTable.OfMap<>(boundary, new Counts(), null);
        table.deleteAll();
        assertThat(cleared[0]).isZero();
        table.host().put(ScriptMap.cast(1), ScriptMap.cast(1));
        table.deleteAll();
        assertThat(cleared[0]).isEqualTo(1);
    }

    private static final String EXPECTED = """
            ArrayList get: 1 1
            ArrayList loop: 11 1001
            ArrayList contains: 11 1001
            ArrayList add: 1 16
            ArrayList add first: 1 31
            ArrayList remove first: 1 16
            ArrayList addAll: 1 46
            ArrayList sort: 36 9672
            ArrayList replaceAll: 11 1031
            ArrayList removeIf: 11 1039
            ArrayList hashCode: 11 1001
            ArrayList toString: 11 1016
            ArrayList clear: 1 16
            host ArrayList get: 1 1
            host ArrayList loop: 11 1001
            host ArrayList contains: 11 1001
            host ArrayList add: 2 2
            host ArrayList add first: 2 17
            host ArrayList remove first: 2 17
            host ArrayList addAll: 12 1032
            host ArrayList sort: 44 10393
            host ArrayList replaceAll: 29 2752
            host ArrayList removeIf: 29 2752
            host ArrayList hashCode: 11 1001
            host ArrayList toString: 21 2016
            host ArrayList clear: 2 17
            host LinkedList get: 1 1
            host LinkedList loop: 11 1001
            host LinkedList contains: 11 1001
            host LinkedList add: 2 2
            host LinkedList add first: 2 17
            host LinkedList remove first: 2 2
            host LinkedList addAll: 12 1032
            host LinkedList sort: 44 10393
            host LinkedList replaceAll: 29 2752
            host LinkedList removeIf: 29 2752
            host LinkedList hashCode: 11 1001
            host LinkedList toString: 21 2016
            host LinkedList clear: 2 79
            HashMap get: 3 3
            HashMap put: 3 3
            HashMap put new: 3 3
            HashMap remove: 3 3
            HashMap merge: 3 3
            HashMap loop: 22 2002
            HashMap containsValue: 12 1002
            HashMap replaceAll: 14 1252
            HashMap removeIf: 13 1159
            HashMap hashCode: 21 2001
            HashMap clear: 1 1
            TreeMap get: 5 10
            TreeMap put: 5 10
            TreeMap put new: 4 11
            TreeMap remove: 5 10
            TreeMap merge: 5 10
            TreeMap loop: 22 2002
            TreeMap containsValue: 12 1002
            TreeMap replaceAll: 14 1252
            TreeMap removeIf: 22 2002
            TreeMap hashCode: 21 2001
            TreeMap clear: 1 1
            host LinkedHashMap get: 2 2
            host LinkedHashMap put: 17 1007
            host LinkedHashMap put new: 17 1007
            host LinkedHashMap remove: 17 1007
            host LinkedHashMap merge: 17 1007
            host LinkedHashMap loop: 32 3002
            host LinkedHashMap containsValue: 22 2002
            host LinkedHashMap replaceAll: 84 8252
            host LinkedHashMap removeIf: 72 6527
            host LinkedHashMap hashCode: 31 3001
            host LinkedHashMap clear: 1 63
            host TreeMap get: 2 2
            host TreeMap put: 17 1007
            host TreeMap put new: 17 1007
            host TreeMap remove: 17 1007
            host TreeMap merge: 17 1007
            host TreeMap loop: 32 3002
            host TreeMap containsValue: 22 2002
            host TreeMap replaceAll: 84 8252
            host TreeMap removeIf: 72 6527
            host TreeMap hashCode: 31 3001
            host TreeMap clear: 1 63
            stream count: 22 2002
            stream filter map toList: 56 5053
            stream sorted: 79 13692
            stream distinct: 55 5476
            stream findFirst: 4 4
            stream groupingBy: 105 8039
            stream joining: 36 3006
            range map sum: 23 2003
            range sorted toArray: 33 3072
            range flatMap: 43 4003""";
}
