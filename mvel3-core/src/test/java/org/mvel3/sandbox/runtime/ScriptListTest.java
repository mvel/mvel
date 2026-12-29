package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Timeout(60)
class ScriptListTest {

    private final Values values = ValuesTest.values(Limits.DEFAULT);

    private ScriptArrayList<Object> list(Object... elements) {
        return list(values, elements);
    }

    private static ScriptArrayList<Object> list(Values values, Object... elements) {
        return new ScriptArrayList<>(values, elements.clone(), elements.length);
    }

    private static ScriptArrayList<Object> numbers(Values values, int size) {
        return list(values, IntStream.range(0, size).boxed().toArray());
    }

    /** Each method that works on elements, for the tests that look at all of them. */
    private static Map<String, Consumer<ScriptList<Object>>> calls() {
        Map<String, Consumer<ScriptList<Object>>> calls = new LinkedHashMap<>();
        calls.put("contains", l -> l.contains(-1));
        calls.put("indexOf", l -> l.indexOf(-1));
        calls.put("lastIndexOf", l -> l.lastIndexOf(-1));
        calls.put("remove(Object)", l -> l.remove((Object) (-1)));
        calls.put("removeIf", l -> l.removeIf(Made.predicate(e -> false)));
        calls.put("replaceAll", l -> l.replaceAll(Made.operator(e -> e)));
        calls.put("sort", l -> l.sort(null));
        calls.put("sort(Comparator)", l -> l.sort(Made.comparator((a, b) -> 0)));
        calls.put("forEach", l -> l.forEach(Made.consumer(e -> {})));
        calls.put("loop", l -> {for (Object ignored : l) {}});
        calls.put("hashCode", ScriptList::hashCode);
        calls.put("toString", ScriptList::toString);
        calls.put("equals", l -> l.equals(numbers(l.values, l.count())));
        calls.put("containsAll", l -> numbers(l.values, l.count() + 1).containsAll(l));
        calls.put("removeAll", l -> l.removeAll(list(l.values)));
        calls.put("retainAll", l -> l.retainAll(list(l.values)));
        return calls;
    }

    @Test
    void eachElementThatIsTouchedCostsAStep() {
        calls().forEach((name, call) -> assertThat(ValuesTest.steps(v -> call.accept(numbers(v, 1000)))).as(name).isBetween(1000L, 520_000L));
        assertThat(ValuesTest.steps(v -> numbers(v, 1000).add(0, 1))).isBetween(15L, 35L);
        assertThat(ValuesTest.steps(v -> numbers(v, 1000).get(1))).isEqualTo(1);
        assertThat(ValuesTest.steps(v -> numbers(v, 1000).size())).isEqualTo(1);
    }

    /** These numbers have to be the same on each JDK. */
    @Test
    void theNumberOfStepsIsAlwaysTheSame() {
        List<Integer> shuffled = new ArrayList<>(IntStream.range(0, 1000).boxed().toList());
        Collections.shuffle(shuffled, new java.util.Random(1));
        Map<String, Long> steps = new LinkedHashMap<>();
        calls().forEach((name, call) -> steps.put(name, ValuesTest.steps(v -> call.accept(list(v, shuffled.toArray())))));

        assertThat(steps.toString()).isEqualTo("{contains=1001, indexOf=1001, lastIndexOf=1001, remove(Object)=1001, removeIf=1016, replaceAll=1031, sort=9716, sort(Comparator)=2030, "
                                             + "forEach=1002, loop=1001, hashCode=1001, toString=1016, equals=2, containsAll=501516, removeAll=2016, retainAll=2031}");
    }

    @Test
    void aListInsideItselfOrSharedManyTimesIsStopped() {
        for (Consumer<Object> call : List.<Consumer<Object>>of(Object::hashCode, Object::toString)) {
            Values own    = ValuesTest.values(Limits.DEFAULT);
            Object shared = "x";
            for (int i = 0; i < 27; i++) {shared = new FixedList<>(own, new Object[] {shared, shared}, true);}
            Object last = shared;
            MeterTest.assertOver(Limit.STEPS, () -> call.accept(last));
        }
        Values own = ValuesTest.values(Limits.DEFAULT);
        ScriptArrayList<Object> itself = list(own);
        itself.add(itself);
        assertThat(itself).hasToString("[(this Collection)]");
        MeterTest.assertOver(Limit.DEPTH, itself::hashCode);
    }

    @Test
    void twoSharedListsAreComparedUpToTheLimit() {
        Values own  = ValuesTest.values(Limits.DEFAULT);
        Object[] two = {"x", "x"};
        for (int i = 0; i < 27; i++) {
            two[0] = list(own, two[0], two[0]);
            two[1] = list(own, two[1], two[1]);
        }
        MeterTest.assertOver(Limit.STEPS, () -> two[0].equals(two[1]));
    }

    @Test
    void memoryIsCharged() {
        MeterTest.assertOver(Limit.MEMORY, () -> {
            ScriptArrayList<Object> list = list(ValuesTest.values(Limits.DEFAULT.withSteps(Long.MAX_VALUE).withTime(java.time.Duration.ofMinutes(1))));
            while (true) {list.addAll(list(list.values, 1, 2, 3, 4)); list.addAll(list);}
        });
        MeterTest.assertOver(Limit.MEMORY, () -> {
            Values own = ValuesTest.values(Limits.DEFAULT);
            while (true) {list(own);}
        });
        MeterTest.assertOver(Limit.MEMORY, () -> {
            ScriptArrayList<Object> list = numbers(ValuesTest.values(Limits.DEFAULT), 100_000);
            while (true) {list.toArray();}
        });
    }

    @Test
    void aCapacityIsOnlyAHint() {
        ScriptArrayList<Object> list = new ScriptArrayList<>(values, Integer.MAX_VALUE);
        assertThat(list.data).hasSize(ScriptArrayList.MAX_HINT);
        list.ensureCapacity(Integer.MAX_VALUE);
        assertThat(list.data).hasSize(ScriptArrayList.MAX_HINT);
        list.trimToSize();
        assertThat(list.data).isEmpty();
        assertThatThrownBy(() -> new ScriptArrayList<>(values, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPartOfAPartCostsNoMoreToRead() {
        Values       own  = ValuesTest.values(Limits.DEFAULT);
        List<Object> part = list(own, 1, 2, 3);
        for (int i = 0; i < 100_000; i++) {part = part.subList(0, 3);}
        long before = own.meter.steps();

        assertThat(part.get(2)).isEqualTo(3);

        assertThat(own.meter.steps() - before).isEqualTo(1);
        part.remove(0);
        assertThat(own.meter.steps() - before).isGreaterThan(100_000);
        assertThat(part.size()).isEqualTo(2);
    }

    @Test
    void aListCannotBeChangedWhileItIsInUse() {
        List<Consumer<ScriptList<Object>>> changes = List.of(l -> l.add(1), l -> l.add(0, 1), l -> l.remove(0), l -> l.remove((Object) 1), l -> l.set(0, 1), List::clear,
                l -> l.addAll(list(1)), l -> l.addAll(0, list(1)), l -> l.removeIf(Made.predicate(e -> true)), l -> l.replaceAll(Made.operator(e -> 5)), l -> l.sort(null), l -> l.retainAll(list()),
                l -> l.removeAll(l), l -> l.subList(0, 1).clear(), l -> l.subList(0, 2).set(0, 1));
        for (Consumer<ScriptList<Object>> change : changes) {
            for (boolean isPart : new boolean[] {false, true}) {
                ScriptArrayList<Object> whole = list(3, 2, 1);
                ScriptList<Object>      list  = isPart ? (ScriptList<Object>) whole.subList(0, 3) : whole;
                assertRefused(() -> list.removeIf(Made.predicate(e -> run(() -> change.accept(whole)))));
                assertRefused(() -> list.replaceAll(Made.operator(e -> run(() -> change.accept(whole)))));
                assertRefused(() -> list.sort(Made.comparator((a, b) -> run(() -> change.accept(whole)) ? 1 : 0)));
                assertRefused(() -> whole.sort(Made.comparator((a, b) -> run(() -> change.accept(list)) ? 1 : 0)));

                assertThat(whole.toArray()).containsExactly(3, 2, 1);
                whole.add(4); // it is open again
            }
        }
    }

    private static void assertRefused(Runnable code) {
        assertThatThrownBy(code::run).isInstanceOf(IllegalStateException.class).hasMessageContaining("while one of its methods goes through it");
    }

    private static boolean run(Runnable code) {
        code.run();
        return true;
    }

    /** An equals of the script, which can change the lists that are being searched. */
    @Test
    void anEqualsCannotChangeWhatIsSearched() {
        ScriptArrayList<?>[] target = {null};
        record Key(int id) {}
        Values own = new Values(Meter.open(Limits.DEFAULT), new Others() {
            @Override
            public boolean equal(Object left, Object right) {
                target[0].clear();
                return false;
            }

            @Override
            public int hash(Object object) {
                target[0].clear();
                return 1;
            }

            @Override
            public int compare(Object left, Object right) {
                return 0;
            }

            @Override
            public String text(Object object) {
                target[0].clear();
                return "";
            }
        });
        ScriptArrayList<Object> receiver = list(own, new Key(1));
        ScriptArrayList<Object> argument = list(own, new Key(2));
        for (ScriptArrayList<Object> changed : List.of(receiver, argument)) {
            target[0] = changed;
            assertRefused(() -> receiver.equals(argument));
            assertRefused(() -> receiver.containsAll(argument));
            assertRefused(() -> receiver.removeAll(argument));
            assertRefused(() -> receiver.retainAll(argument));
        }
        target[0] = receiver;
        assertRefused(() -> receiver.contains(new Key(1)));
        assertRefused(() -> receiver.remove(new Key(1)));
        assertRefused(receiver::hashCode);
        assertRefused(receiver::toString);
        assertThat(receiver.locks + argument.locks).isZero();
    }

    @Test
    void anExceptionInACallbackChangesNothing() {
        ScriptArrayList<Object> list = list(3, 2, 1);
        Comparator<Object> failing = Made.comparator((a, b) -> {throw new IllegalArgumentException("mine");});
        int[] calls = {0};

        assertThatThrownBy(() -> list.sort(failing)).hasMessage("mine");
        assertThatThrownBy(() -> list.replaceAll(Made.operator(e -> {if (calls[0]++ == 1) {throw new IllegalArgumentException("mine");} return 0;}))).hasMessage("mine");
        assertThatThrownBy(() -> list.removeIf(Made.predicate(e -> {if (e.equals(1)) {throw new IllegalArgumentException("mine");} return true;}))).hasMessage("mine");

        assertThat(list.toArray()).containsExactly(3, 2, 1);
        assertThat(list.locks).isZero();
    }

    @Test
    void trimToSizeEndsALoop() {
        ScriptArrayList<Object> list = list(1, 2);
        assertThatThrownBy(() -> {for (Object ignored : list) {list.trimToSize();}}).isInstanceOf(ConcurrentModificationException.class);
    }

    @Test
    void forEachIsLikeALoop() {
        ScriptArrayList<Object> list = list(1, 2);
        list.forEach(Made.consumer(e -> list.set(0, 5)));
        assertThat(list.toArray()).containsExactly(5, 2);

        assertThatThrownBy(() -> list.forEach(Made.consumer(e -> list.add(3)))).isInstanceOf(ConcurrentModificationException.class);
        assertThat(list.toArray()).containsExactly(5, 2, 3);
        assertThatThrownBy(() -> list.forEach(Made.consumer(e -> {if (e.equals(3)) {list.clear();}}))).isInstanceOf(ConcurrentModificationException.class);
    }

    @Test
    void aLoopNoticesChanges() {
        ScriptArrayList<Object> list = list(1, 2, 3);
        assertThatThrownBy(() -> {for (Object e : list) {list.remove(e);}}).isInstanceOf(ConcurrentModificationException.class);
        List<Object> part = list.subList(0, 1);
        list.add(4);
        assertThatThrownBy(part::size).isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> part.add(1)).isInstanceOf(ConcurrentModificationException.class);
        Iterator<Object> all = list.iterator();
        all.next();
        list.sort(null);
        assertThatThrownBy(all::next).isInstanceOf(ConcurrentModificationException.class);
    }

    /** At whatever step the limit comes, a list is as before a call or as after it. */
    @Test
    void theLimitComesBetweenChanges() {
        List<Consumer<List<Object>>> script = List.of(l -> l.add(9), l -> l.addAll(0, new ArrayList<>()), l -> l.sort(null), l -> l.removeIf(Made.predicate(e -> e.equals(3))), l -> l.replaceAll(Made.operator(e -> (Integer) e + 1)),
                                                      l -> l.subList(1, 4).clear(), l -> l.remove((Object) 5), l -> l.set(0, 7), l -> l.add(1, 8), List::clear);
        List<Object>       java   = new ArrayList<>(List.of(5, 3, 4, 3, 2, 1));
        List<List<Object>> states = new ArrayList<>(List.of(new ArrayList<>(java)));
        for (Consumer<List<Object>> call : script) {
            call.accept(java);
            states.add(new ArrayList<>(java));
        }
        for (int limit = 1; ; limit++) {
            Values                  own  = ValuesTest.values(Limits.DEFAULT.withSteps(limit));
            ScriptArrayList<Object> list = list(own, 5, 3, 4, 3, 2, 1);
            int                     done = 0;
            try {
                for (Consumer<List<Object>> call : script) {
                    if (done == 1) {list.addAll(0, list(own));} else {call.accept(list);}
                    done++;
                }
                assertThat(limit).isGreaterThan(40);
                return;
            } catch (LimitReached e) {
                assertThat(Arrays.copyOf(list.data, list.size)).as("limit " + limit).isEqualTo(states.get(done).toArray());
                assertThat(list.locks).isZero();
            }
        }
    }

    @Test
    void afterItsEvaluationAListIsOfNoUse() {
        ScriptArrayList<Object> list = list(1, 2);
        Iterator<Object>        loop = list.iterator();
        values.meter.close();

        calls().forEach((name, call) -> assertThatThrownBy(() -> call.accept(list)).as(name).isInstanceOf(IllegalStateException.class));
        assertThatThrownBy(loop::next).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(list::size).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> list.add(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> list.get(0)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void collectionsOfTheHostAreNoArguments() {
        ScriptArrayList<Object> list = list(1);
        List<Object>            host = new ArrayList<>(List.of(1));
        for (Consumer<Collection<Object>> call : List.<Consumer<Collection<Object>>>of(list::addAll, list::removeAll, list::retainAll, list::containsAll, c -> list.addAll(0, c))) {
            assertThatThrownBy(() -> call.accept(host)).isInstanceOf(SecurityException.class).hasMessage("java.util.ArrayList is not a collection of this script");
        }
    }

    /** A default method of the JDK would work, but not be charged fully, and a later JDK can bring new ones. */
    @Test
    void eachMethodAScriptCanCallIsOurOwn() {
        List<String> granted = List.of("size", "isEmpty", "toArray", "add", "contains", "remove", "containsAll", "addAll", "removeAll", "retainAll", "clear", "stream", "removeIf", "get", "set",
                                       "indexOf", "lastIndexOf", "subList", "replaceAll", "sort", "iterator", "forEach", "equals", "hashCode", "toString");
        for (Class<?> type : List.of(ScriptArrayList.class, FixedList.class, ArrayView.class, PartOfList.class, HostList.class, HostEnds.OfList.class)) {
            for (Method method : type.getMethods()) {
                if (!granted.contains(method.getName())) {continue;}
                assertThat(method.getDeclaringClass().getPackage()).as(method.toString()).isEqualTo(ScriptList.class.getPackage());
            }
        }
    }
}
