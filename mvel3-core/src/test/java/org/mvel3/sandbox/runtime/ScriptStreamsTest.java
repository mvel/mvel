package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.BaseStream;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mvel3.sandbox.runtime.MeterTest.assertOver;

class ScriptStreamsTest {

    private final Boundary boundary = new Boundary(ValuesTest.values(Limits.DEFAULT), 20);
    private final Values   values   = boundary.values;

    private Stream<Object> of(Object... elements) {
        return ScriptStreams.streamOf(values, elements);
    }

    private List<Object> list(Object... elements) {
        return ScriptCollections.newArrayList(values, ScriptCollections.listOf(values, elements));
    }

    private <T> T enter(Object host) {
        return ScriptMap.cast(boundary.enter(host));
    }

    private static Stream<Object> endless(Values values) {
        return ScriptStreams.streamGenerate(values, Made.supplier(() -> 1));
    }

    // Limits

    @Test
    void anEndlessStreamEndsWithTheLimit() {
        List<Function<Stream<Object>, Stream<?>>> stages = List.of(s -> s, s -> s.filter(Made.predicate(e -> false)), s -> s.map(Made.function(e -> e)), s -> s.peek(Made.consumer(e -> {})), s -> s.distinct(), s -> s.sorted(),
                                                                   s -> s.skip(Long.MAX_VALUE), s -> s.dropWhile(Made.predicate(e -> true)), s -> s.flatMap(Made.function(e -> null)), s -> s.takeWhile(Made.predicate(e -> true)),
                                                                   s -> s.mapMulti(Made.biConsumer((e, r) -> {})), s -> s.limit(Long.MAX_VALUE), s -> s.unordered(), s -> s.mapToInt(Made.toInt(e -> 1)).sorted().boxed());
        List<Consumer<Stream<?>>> last = List.of(s -> s.count(), s -> s.toList(), s -> s.toArray(), s -> s.forEach(Made.consumer(e -> {})), s -> s.reduce(Made.binaryOperator((l, r) -> null)), s -> s.max(Made.comparator((l, r) -> 0)),
                                                 s -> s.allMatch(Made.predicate(e -> true)), s -> s.noneMatch(Made.predicate(e -> false)), s -> s.mapToDouble(Made.toDouble(e -> 1)).average());
        for (int i = 0; i < stages.size(); i++) {
            for (int j = 0; j < last.size(); j++) {
                Values own = ValuesTest.values(Limits.DEFAULT.withSteps(20_000));
                int    k   = j;
                Stream<?> stream = stages.get(i).apply(endless(own));
                assertThatThrownBy(() -> last.get(k).accept(stream)).as("%s %s", i, j).isInstanceOf(LimitReached.class);
            }
        }
        for (Consumer<Values> code : List.<Consumer<Values>>of(v -> ScriptStreams.longStreamRange(v, 0, Long.MAX_VALUE).sum(), v -> ScriptStreams.intStreamRangeClosed(v, 0, Integer.MAX_VALUE).max(),
                                                               v -> ScriptStreams.doubleStreamIterate(v, 1, Made.doubleUnaryOperator(d -> d)).sum(), v -> ScriptStreams.lines(v, "\n".repeat(30_000)).count(),
                                                               v -> endless(v).collect(ScriptCollectors.collectorsCounting(v)), v -> endless(v).flatMap(Made.function(e -> endless(v))).count())) {
            assertOver(Limit.STEPS, () -> code.accept(ValuesTest.values(Limits.DEFAULT.withSteps(20_000))));
        }
    }

    @Test
    void whatIsWantedOfAnEndlessStream() {
        assertThat(endless(values).findFirst()).contains(1);
        assertThat(endless(values).flatMap(Made.function(e -> endless(values))).limit(3).toList().toString()).isEqualTo("[1, 1, 1]");
        assertThat(endless(values).anyMatch(Made.predicate(e -> true))).isTrue();
        assertThat(ScriptStreams.streamConcat(values, endless(values), endless(values)).limit(2).count()).isEqualTo(2);
        assertThat(ScriptStreams.intStreamRangeClosed(values, Integer.MAX_VALUE, Integer.MAX_VALUE).sum()).isEqualTo(Integer.MAX_VALUE);
        assertThat(ScriptStreams.longStreamRange(values, Long.MIN_VALUE, Long.MAX_VALUE).skip(1).limit(1).sum()).isEqualTo(Long.MIN_VALUE + 1);
    }

    @Test
    void manyStagesEndWithTheLimitOfDepth() {
        for (int i = 0; i < 4; i++) {
            Values         own    = ValuesTest.values(Limits.DEFAULT);
            Stream<Object> stream = ScriptStreams.streamOf(own, (Object) 1);
            for (int k = 0; k < 10_000; k++) {
                stream = i == 0 ? stream.map(Made.function(e -> e)) : i == 1 ? stream.unordered() : i == 2 ? ScriptStreams.streamConcat(own, stream, ScriptStreams.streamEmpty(own)) : stream.sorted();
            }
            assertOver(Limit.DEPTH, stream::count);
        }
        Values own = ValuesTest.values(Limits.DEFAULT);
        Collector<Object, ?, ?> collector = ScriptCollectors.collectorsToList(own);
        for (int i = 0; i < 10_000; i++) {collector = ScriptCollectors.collectorsFiltering(own, Made.predicate(e -> true), collector);}
        Collector<Object, ?, ?> all = collector;
        assertOver(Limit.DEPTH, () -> ScriptStreams.streamEmpty(own).collect(all));
    }

    /** The results of a function can go on after the end, and the function can be called from its own results. */
    @Test
    void theResultsOfMapMultiCannotBeKept() {
        List<Consumer<Object>> kept = new ArrayList<>();
        assertThat(of(1, 2).mapMulti(Made.biConsumer((e, results) -> {
            kept.add(results);
            for (int i = 0; i < 10; i++) {results.accept(i);}
        })).limit(3).count()).isEqualTo(3);
        assertThat(kept).hasSize(1).allMatch(k -> k instanceof ScriptMade);
        assertThatThrownBy(() -> kept.get(0).accept(1)).isInstanceOf(IllegalStateException.class);

        kept.clear();
        assertThatThrownBy(() -> of(2, 1).mapMulti(Made.biConsumer((e, results) -> {
            kept.add(results);
            results.accept(e);
        })).sorted(Made.comparator((l, r) -> {
            kept.get(0).accept(3);
            return 0;
        })).count()).isInstanceOf(IllegalStateException.class);

        kept.clear();
        assertThatThrownBy(() -> of(1).mapMulti(Made.biConsumer((e, results) -> {
            kept.add(results);
            results.accept(e);
        })).forEach(Made.consumer(e -> kept.get(0).accept(e)))).isInstanceOf(IllegalStateException.class).hasMessageContaining("busy");
        assertThatThrownBy(() -> kept.get(0).accept(1)).as("after an exception").isInstanceOf(IllegalStateException.class).hasMessageContaining("ended");
        assertThat(values.meter.takeDeepest()).isPositive();
        values.meter.checkTime();
    }

    /** The map is one of the script, which puts a group under many keys. Each would be finished, and make a text of its own. */
    @Test
    void aGroupIsFinishedOnce() {
        for (boolean isAtTheEnd : new boolean[] {false, true}) {
            Map<Object, Object> map = ScriptCollections.newHashMap(values);
            assertThatThrownBy(() -> of("a", "b").collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> {
                if (e.equals("b")) {
                    for (int i = 2; i < 5; i++) {map.put(i, map.get(1));}
                }
                return isAtTheEnd ? 1 : e.equals("a") ? 1 : 2;
            }), Made.supplier(() -> ScriptMap.cast(map)), ScriptMap.cast(ScriptCollectors.collectorsJoining(values))))).isInstanceOf(IllegalStateException.class).hasMessageContaining("while groups were collected");
        }
    }

    /** Otherwise one collector gets what another one has so far, for instance an object of the host as its own sum. */
    @Test
    void aGroupBelongsToOneRun() {
        class Host extends java.util.DoubleSummaryStatistics {
            @Override
            public void accept(double value) {
                throw new AssertionError("called");
            }
        }
        Object              host = enter(new Host());
        Map<Object, Object> map  = ScriptCollections.newHashMap(values);
        Supplier<Map<Object, Object>> same = Made.supplier(() -> map);
        List<Object> got = new ArrayList<>();
        of("k").collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), same, ScriptCollectors.collectorsReducing(values, host, Made.binaryOperator((l, r) -> {
            assertThatThrownBy(() -> of("k").collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), same, ScriptCollectors.collectorsTeeing(values,
                    ScriptCollectors.collectorsSummingDouble(values, Made.toDouble(e -> 42)), ScriptCollectors.collectorsCounting(values), Made.biFunction((a, b) -> a))))).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> of("k").collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), same, ScriptMap.cast(ScriptCollectors.collectorsToList(values))))).isInstanceOf(ClassCastException.class);
            got.add(l);
            return l;
        }))));
        assertThat(got).containsExactly(host);
        assertThat(map.get("k")).isSameAs(host);
    }

    @Test
    void groupsWithoutALastStepCanBeGoneOnWith() {
        Map<Object, List<Object>> all = ScriptCollections.newHashMap(values);
        for (int i = 0; i < 2; i++) {
            of("a", "b").collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), Made.supplier(() -> all), ScriptCollectors.collectorsMapping(values, Made.<Object, Object>function(e -> e + "x"), ScriptCollectors.collectorsToList(values))));
        }
        assertThat(all.toString()).isEqualTo("{a=[ax, ax], b=[bx, bx]}");
    }

    /** Numbers are all alike inside, so a script that gets round the types would read the bits of one kind as another. */
    @Test
    void eachKindOfStreamStaysWhatItIs() {
        for (Executable code : List.<Executable>of(() -> of(1).flatMapToLong(ScriptMap.cast(Made.function(e -> ScriptStreams.doubleStreamOf(values, 1.5)))).sum(), () -> of(1).flatMapToInt(ScriptMap.cast(Made.function(e -> ScriptStreams.longStreamOf(values, 1L << 40)))).sum(),
                                                   () -> of(1).flatMap(ScriptMap.cast(Made.function(e -> ScriptStreams.intStreamOf(values, 7)))).count(), () -> of(1).flatMapToDouble(ScriptMap.cast(Made.function(e -> of(1)))).sum(),
                                                   () -> of(1).collect(ScriptCollectors.collectorsFlatMapping(values, ScriptMap.cast(Made.function(e -> ScriptStreams.intStreamOf(values, 7))), ScriptCollectors.collectorsToList(values))))) {
            assertThatThrownBy(code::execute).isInstanceOf(ClassCastException.class);
        }
    }

    @Test
    void singleCasesThatRandomChainsMiss() {
        assertThatThrownBy(() -> of(null, 1).findFirst()).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> of(1, 2).reduce(Made.binaryOperator((l, r) -> null))).isInstanceOf(NullPointerException.class);
        List<Object> order = new ArrayList<>();
        of(1, 2).collect(ScriptCollectors.collectorsPartitioningBy(values, Made.predicate(e -> e.equals(1)), ScriptCollectors.collectorsCollectingAndThen(values, ScriptCollectors.collectorsToList(values), Made.function(l -> order.add(l.get(0))))));
        assertThat(order).as("true comes first").containsExactly(1, 2);
        List<Object> changed = list(1, 2);
        assertThatThrownBy(() -> changed.stream().anyMatch(Made.predicate(e -> changed.add(3)))).isInstanceOf(ConcurrentModificationException.class);
        assertThat(ScriptStreams.stream(values, java.util.OptionalLong.of(5)).sum()).isEqualTo(5);
        assertThat(ScriptStreams.stream(values, java.util.OptionalDouble.of(1.5)).sum()).isEqualTo(1.5);
        assertThat(ScriptStreams.stream(values, java.util.OptionalInt.of(5)).sum()).isEqualTo(5);
        assertThat(ScriptStreams.doubleStreamConcat(values, ScriptStreams.doubleStreamOf(values, 1.0), ScriptStreams.doubleStreamOf(values, 2.0)).toArray()).containsExactly(1.0, 2.0);
        assertThat(ScriptStreams.arraysStream(values, new int[] {1, 2, 3}, 1, 2).toArray()).containsExactly(2);
        assertThat(ScriptStreams.arraysStream(values, new long[] {1, 2, 3}, 1, 2).toArray()).containsExactly(2);
        assertThat(ScriptStreams.arraysStream(values, new double[] {1, 2, 3}, 1, 2).toArray()).containsExactly(2);
        for (int[] part : new int[][] {{0, 4}, {-1, 2}, {2, 1}}) {
            for (Object array : List.of(new int[3], new long[3], new double[3], new Object[3])) {
                assertThatThrownBy(() -> {
                    if (array instanceof int[] a) {ScriptStreams.arraysStream(values, a, part[0], part[1]);}
                    if (array instanceof long[] a) {ScriptStreams.arraysStream(values, a, part[0], part[1]);}
                    if (array instanceof double[] a) {ScriptStreams.arraysStream(values, a, part[0], part[1]);}
                    if (array instanceof Object[] a) {ScriptStreams.arraysStream(values, a, part[0], part[1]);}
                }).isInstanceOf(ArrayIndexOutOfBoundsException.class);
            }
        }
        assertThat(ScriptStreams.intStreamOf(values, 7).toArray()).containsExactly(7);
        List<Object> seen = new ArrayList<>();
        of(1).forEachOrdered(Made.consumer(seen::add));
        ScriptStreams.intStreamOf(values, 2).forEachOrdered(Made.intConsumer(seen::add));
        ScriptStreams.longStreamOf(values, 3).forEachOrdered(Made.longConsumer(seen::add));
        ScriptStreams.doubleStreamOf(values, 4).forEachOrdered(Made.doubleConsumer(seen::add));
        assertThat(seen).containsExactly(1, 2, 3L, 4.0);
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsToUnmodifiableSet(values)).add(1)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsToUnmodifiableList(values)).add(1)).isInstanceOf(UnsupportedOperationException.class);
        Function<Object, Object> same = Made.function(e -> e);
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsToUnmodifiableMap(values, same, same)).put(1, 1)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsToUnmodifiableMap(values, same, same, Made.binaryOperator((l, r) -> l))).put(1, 1)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void theMemoryOfElementsIsCharged() {
        for (Consumer<Values> code : List.<Consumer<Values>>of(v -> ScriptStreams.intStreamRange(v, 0, 1_000_000).toArray(), v -> ScriptStreams.longStreamRange(v, 0, 1_000_000).sorted().sum(), v -> ScriptStreams.intStreamRange(v, 0, 1_000_000).boxed().toList(),
                                                               v -> ScriptStreams.intStreamRange(v, 0, 1_000_000).distinct().count(), v -> ScriptStreams.doubleStreamOf(v, new double[1_000_000]).boxed().count())) {
            assertOver(Limit.MEMORY, () -> code.accept(ValuesTest.values(LikeJava.MANY.withAllocatedBytes(10_000_000))));
        }
        // numbers are not boxed
        assertThat(ScriptStreams.intStreamRange(ValuesTest.values(Limits.DEFAULT.withAllocatedBytes(10_000)), 0, 100_000).filter(Made.intPredicate(i -> i % 2 == 0)).map(Made.intUnaryOperator(i -> 1)).sum()).isEqualTo(50_000);
    }

    // Use

    @Test
    void aStreamIsUsedOnce() {
        List<Function<Stream<Object>, Object>> uses = List.of(Stream::count, Stream::distinct, Stream::toList, Stream::unordered, s -> s.limit(1), s -> s.mapToInt(Made.toInt(e -> 1)), s -> ScriptStreams.streamConcat(values, s, of()),
                                                              s -> s.collect(ScriptCollectors.collectorsToList(values)), Stream::findFirst);
        for (Function<Stream<Object>, Object> first : uses) {
            for (Function<Stream<Object>, Object> second : uses) {
                Stream<Object> stream = of(1, 2);
                first.apply(stream);
                assertThatThrownBy(() -> second.apply(stream)).isInstanceOf(IllegalStateException.class).hasMessage("stream has already been operated upon or closed");
            }
        }
        Stream<Object> twice = of(1);
        assertThatThrownBy(() -> ScriptStreams.streamConcat(values, twice, twice)).isInstanceOf(IllegalStateException.class);
        List<Stream<Object>> itself = new ArrayList<>();
        itself.add(of(1, 2).flatMap(Made.function(e -> itself.get(0))));
        assertThatThrownBy(() -> itself.get(0).count()).isInstanceOf(IllegalStateException.class);
        // a mistake does not use it
        Stream<Object> stream = of(1);
        assertThatThrownBy(() -> stream.limit(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> stream.map(null)).isInstanceOf(NullPointerException.class);
        assertThat(stream.skip(0)).isSameAs(stream);
        assertThat(stream.count()).isEqualTo(1);
    }

    @Test
    void aStreamBelongsToItsEvaluation() {
        Values         other  = ValuesTest.values(Limits.DEFAULT);
        Stream<Object> stream = ScriptStreams.streamOf(other, (Object) 1);
        assertThatThrownBy(() -> ScriptStreams.streamConcat(values, stream, of())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> stream)).count()).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsToList(other))).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> boundary.enter(stream)).isInstanceOf(SecurityException.class);
        Stream<Object> after = of(1);
        values.meter.close();
        assertThatThrownBy(after::count).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(after::distinct).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aCollectionIsReadWhenTheStreamRuns() {
        List<Object>   list   = list(1, 2);
        Stream<Object> stream = list.stream();
        list.add(3);
        assertThat(stream.count()).isEqualTo(3);
        for (Collection<Object> all : List.<Collection<Object>>of(list, ScriptCollections.newHashSet(values, list), ScriptCollections.newArrayDeque(values, list))) {
            for (int when = 1; when <= 3; when++) {
                int last = when;
                assertThatThrownBy(() -> all.stream().forEach(Made.consumer(e -> {
                    if (e.equals(last)) {all.add(7 + last);}
                }))).isInstanceOf(ConcurrentModificationException.class);
            }
        }
        assertThat(ScriptMap.<Map<Object, Object>>cast(ScriptCollections.mapOf(values, "a", 1)).entrySet().stream().map(Made.function(Map.Entry::getValue)).toList().toString()).isEqualTo("[1]");
    }

    @Test
    void whatComesOut() {
        List<Object> fixed = of(1, null).toList();
        assertThatThrownBy(() -> fixed.add(1)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(fixed.contains(null)).isTrue();
        assertThat(boundary.result(of(3, 1).sorted().collect(ScriptCollectors.collectorsToList(values)))).isEqualTo(List.of(1, 3)).isInstanceOf(ArrayList.class);
        Map<Boolean, List<Object>> parts = of(1, 2, 3).collect(ScriptCollectors.collectorsPartitioningBy(values, Made.predicate(e -> (Integer) e > 1)));
        assertThat(parts.toString()).isEqualTo("{false=[1], true=[2, 3]}");
        assertThatThrownBy(() -> parts.put(true, null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> of(1, 1).collect(ScriptCollectors.collectorsToMap(values, Made.function(e -> e), Made.function(e -> e)))).isInstanceOf(IllegalStateException.class).hasMessageStartingWith("Duplicate key.");
    }

    /** What a collector has so far is in a map that a script can see. */
    @Test
    void aGroupIsOfNoUseBeforeTheEnd() {
        Map<Object, Object> map = ScriptCollections.newTreeMap(values);
        List<String>        got = new ArrayList<>();
        Map<Object, Long> groups = of(1, 1, 1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> {
            Object group = map.get(1);
            if (group != null) {
                assertThatThrownBy(() -> ScriptObjects.receiver(group)).isInstanceOf(SecurityException.class);
                assertThatThrownBy(() -> values.compare(group, group)).isInstanceOf(ClassCastException.class);
                assertThat(values.equal(group, 1)).isFalse();
                got.add(values.text(group));
            }
            return e;
        }), Made.supplier(() -> ScriptMap.cast(map)), ScriptCollectors.collectorsCounting(values)));
        assertThat(groups.toString()).isEqualTo("{1=3}");
        assertThat(got).hasSize(2).allMatch(text -> !text.contains("state") && !text.contains("[J"));

        map.put(1, "foreign");
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), Made.supplier(() -> ScriptMap.cast(map)), ScriptCollectors.collectorsCounting(values)))).isInstanceOf(ClassCastException.class);
        Map<Object, Object> host = ScriptMap.cast(boundary.enterToChange(new java.util.HashMap<>()));
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), Made.supplier(() -> ScriptMap.cast(host)), ScriptCollectors.collectorsCounting(values)))).isInstanceOf(SecurityException.class);
    }

    // The host

    @Test
    void streamsOfTheHostComeIn() {
        List<Object> inner = new ArrayList<>(List.of(1));
        assertThat(this.<Stream<List<Object>>>enter(Stream.of(inner)).toList().get(0)).isInstanceOf(HostView.class);
        assertThat(this.<IntStream>enter(IntStream.of(1, 2)).sum()).isEqualTo(3);
        assertThat(this.<LongStream>enter(LongStream.of(1, 2)).max()).hasValue(2);
        assertThat(this.<DoubleStream>enter(DoubleStream.of(1.5, -0.0)).sorted().toArray()).containsExactly(-0.0, 1.5);
        assertThat(this.<Optional<Stream<Object>>>enter(Optional.of(Stream.of(1))).get().count()).isEqualTo(1);
        assertThat(this.<Stream<Object>>enter(Stream.of(3, 1, 2).parallel()).sorted().toList().toString()).isEqualTo("[1, 2, 3]");
        // only as many as are wanted
        int[] made = {0};
        assertThat(this.<Stream<Object>>enter(Stream.generate(() -> ++made[0])).limit(3).count()).isEqualTo(3);
        assertThat(made[0]).isEqualTo(3);
        assertThat(this.<Stream<Object>>enter(Stream.of(1).flatMap(e -> Stream.generate(() -> ++made[0]))).findFirst()).contains(4);
        assertThat(this.<Stream<Object>>enter(Stream.generate(() -> ++made[0])).limit(0).count()).isZero();
        assertThat(made[0]).isEqualTo(4);
        Stream<Object> twice = Stream.of(1);
        this.<Stream<Object>>enter(twice).count();
        assertThatThrownBy(() -> this.<Stream<Object>>enter(twice).count()).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> Stream.of(1))).count()).as("has to come in first").isInstanceOf(SecurityException.class);
    }

    private Stream<Object> closing(List<Object> closed, Object name, Object... elements) {
        return enter(Stream.of(elements).onClose(() -> closed.add(name)));
    }

    /** As in Java, so that {@code flatMap(e -> host.lines(e))} does not leave files open. */
    @Test
    void innerStreamsOfTheHostAreClosed() {
        List<Object> closed = new ArrayList<>();
        assertThat(of(1, 2).flatMap(Made.function(e -> closing(closed, e, e, "x").filter(Made.predicate(x -> !closed.contains(x))).map(Made.function(x -> x)))).toList().toString()).isEqualTo("[1, x, 2, x]");
        assertThat(closed).containsExactly(1, 2);
        closed.clear();
        of(1, 2).collect(ScriptCollectors.collectorsFlatMapping(values, Made.function(e -> closing(closed, e, e)), ScriptCollectors.collectorsToList(values)));
        assertThat(closed).containsExactly(1, 2);
        closed.clear();
        of(1).flatMapToInt(Made.function(e -> this.<IntStream>enter(IntStream.of(1).onClose(() -> closed.add("int"))))).sum();
        of(1).flatMapToLong(Made.function(e -> this.<LongStream>enter(LongStream.of(1).onClose(() -> closed.add("long"))))).sum();
        of(1).flatMapToDouble(Made.function(e -> this.<DoubleStream>enter(DoubleStream.of(1).onClose(() -> closed.add("double"))))).sum();
        assertThat(closed).containsExactly("int", "long", "double");
        closed.clear();
        // both sides, also the one that was not needed
        assertThat(of(1).flatMap(Made.function(e -> ScriptStreams.streamConcat(values, closing(closed, "left", 1), closing(closed, "right", 2)))).findFirst()).contains(1);
        assertThat(closed).containsExactly("left", "right");
        closed.clear();
        closing(closed, "outer", 1).count();
        ScriptStreams.streamConcat(values, closing(closed, "outer", 1), of(1)).toList();
        closing(closed, "outer", 1).flatMap(Made.function(e -> of(e))).toList();
        assertThat(closed).as("not an inner one").isEmpty();
    }

    @Test
    void innerStreamsAreClosedAfterAnException() {
        List<Object> closed = new ArrayList<>();
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> closing(closed, 1, 0))).map(Made.function(e -> 1 / (Integer) e)).toList()).isInstanceOf(ArithmeticException.class);
        assertThat(closed).containsExactly(1);

        Stream<Object> used = closing(closed, 3, 1);
        used.count();
        for (int i = 0; i < 2; i++) {assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> used)).count()).isInstanceOf(IllegalStateException.class);}
        assertThat(closed).as("used before, and closed once").containsExactly(1, 3);

        Function<Object, Stream<Object>> failing = Made.function(e -> enter(Stream.of(0).onClose(() -> {
            throw new UnsupportedOperationException();
        })));
        assertThatThrownBy(() -> of(1).flatMap(failing).count()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> of(1).flatMap(failing).map(Made.function(e -> 1 / (Integer) e)).toList()).isInstanceOf(ArithmeticException.class).satisfies(e -> assertThat(e.getSuppressed()).hasSize(1));
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> ScriptStreams.streamConcat(values, failing.apply(e), closing(closed, 4, 1)))).count()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(closed).as("the others too").endsWith(4);
    }

    @Test
    void innerStreamsAreClosedAfterALimit() {
        List<Object> closed = new ArrayList<>();
        assertOver(Limit.STEPS, () -> of(1).flatMap(Made.function(e -> this.<Stream<Object>>enter(Stream.<Object>generate(() -> 1).onClose(() -> closed.add(2))))).count());
        assertThat(closed).containsExactly(2);
    }

    /** What comes from the elements could be caught, but not a limit. */
    @Test
    void aLimitWhileClosingGoesFirst() {
        assertOver(Limit.STEPS, () -> of(1).flatMap(Made.function(e -> enter(Stream.of(0).onClose(() -> {
            while (true) {values.meter.step();}
        })))).map(Made.function(e -> 1 / (Integer) e)).toList());
    }

    /** A class of the host may not expect to be closed twice. */
    @Test
    void eachIsClosedOnce() {
        int[] closed = {0};
        Stream<Object> host = ScriptMap.cast(Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Stream.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("close")) {closed[0]++;}
            return method.getName().equals("sequential") ? proxy : method.getName().equals("anyMatch") ? false : null;
        }));
        Stream<Object> inner = ScriptStreams.streamConcat(values, of(1), enter(host)); // the right side counts too
        of(1).flatMap(Made.function(e -> inner)).count();
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> inner)).count()).isInstanceOf(IllegalStateException.class);
        assertThat(closed[0]).isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void throwUndeclared(Throwable error) throws T {
        throw (T) error;
    }

    /** Some languages throw what they do not declare. That must not leave the others open, nor hide a limit. */
    @Test
    void undeclaredExceptionsWhileClosing() {
        List<Object> closed = new ArrayList<>();
        Runnable     fail   = () -> ScriptStreamsTest.<RuntimeException>throwUndeclared(new java.io.IOException());
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> ScriptStreams.streamConcat(values, enter(Stream.of(1).onClose(fail)), closing(closed, "right", 2)))).count()).isInstanceOf(java.io.IOException.class);
        assertThat(closed).containsExactly("right");
        assertOver(Limit.STEPS, () -> of(1).flatMap(Made.function(e -> this.<Stream<Object>>enter(Stream.<Object>generate(() -> 1).onClose(fail)))).count());
    }

    @Test
    void whichExceptionCountsWhileClosing() {
        Function<Throwable, Stream<Object>> failing = error -> enter(Stream.<Object>of(0).onClose(() -> ScriptStreamsTest.<RuntimeException>throwUndeclared(error)));
        // an error goes first, but keeps what was there
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> failing.apply(new AssertionError("closing")))).map(Made.function(e -> 1 / (Integer) e)).toList())
                .isInstanceOf(AssertionError.class).satisfies(e -> assertThat(e.getSuppressed()).singleElement().isInstanceOf(ArithmeticException.class));
        // a limit goes before other errors
        LimitReached limit = new LimitReached(Limit.TIME);
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> failing.apply(limit))).forEach(Made.consumer(e -> {
            throw new StackOverflowError();
        }))).isSameAs(limit);
        // the same one again cannot be its own suppressed one
        ArithmeticException same = new ArithmeticException();
        assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> ScriptStreams.streamConcat(values, failing.apply(same), failing.apply(same)))).forEach(Made.consumer(e -> {
            throw same;
        }))).isSameAs(same);
        assertThat(same.getSuppressed()).isEmpty();
    }

    /** Otherwise a script could collect traces that nobody has charged for. */
    @Test
    void failingToCloseIsCharged() {
        RuntimeException mine = ScriptErrors.newIllegalStateException(values);
        long steps = values.meter.steps();
        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> enter(Stream.of(0).onClose(() -> {
                throw new IllegalArgumentException();
            })))).forEach(Made.consumer(e -> {
                throw mine;
            }))).isSameAs(mine);
        }
        assertThat(mine.getSuppressed()).isEmpty();
        assertThat(values.meter.steps() - steps).isGreaterThan(400);
        ArithmeticException java = new ArithmeticException();
        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> of(1).flatMap(Made.function(e -> enter(Stream.of(0).onClose(() -> {
                throw new IllegalArgumentException();
            })))).forEach(Made.consumer(e -> {
                throw java;
            }))).isSameAs(java);
        }
        assertThat(java.getSuppressed()).hasSize(3);
    }

    /** The host may swallow the limit in its handler. */
    @Test
    void aLimitSwallowedWhileClosingIsNoticed() {
        assertOver(Limit.STEPS, () -> of(1).flatMap(Made.function(e -> enter(Stream.of(0).onClose(() -> {
            try {
                while (true) {values.meter.step();}
            } catch (LimitReached ignored) {
                // as a careless host would
            }
        })))).count());
    }

    /** Collectors without a last step collect in the map of the script, which can put anything there. */
    @Test
    void theStateInTheMapOfTheScriptCanBeAnything() {
        List<java.util.function.Supplier<java.util.stream.Collector<Object, ?, ?>>> inner = List.of(() -> ScriptMap.cast(ScriptCollectors.collectorsToList(values)), () -> ScriptMap.cast(ScriptCollectors.collectorsToSet(values)),
                () -> ScriptMap.cast(ScriptCollectors.collectorsToMap(values, Made.function(e -> e), Made.function(e -> e))), () -> ScriptMap.cast(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e))));
        for (java.util.function.Supplier<java.util.stream.Collector<Object, ?, ?>> each : inner) {
            for (Object other : new Object[] {"text", 1, new Object[] {1}, new int[1], new Thread("host")}) {
                Map<Object, Object> map = ScriptCollections.newHashMap(values);
                map.put(1, other);
                assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> 1), Made.supplier(() -> ScriptMap.cast(map)), ScriptMap.cast(each.get())))).isInstanceOf(ClassCastException.class);
            }
            // not wrapped by the boundary, as if a check was missing
            Map<Object, Object> raw = ScriptCollections.newHashMap(values);
            raw.put(1, each == inner.get(0) || each == inner.get(1) ? new ArrayList<>() : new java.util.HashMap<>());
            assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> 1), Made.supplier(() -> ScriptMap.cast(raw)), ScriptMap.cast(each.get())))).isInstanceOf(SecurityException.class);
        }
        Map<Object, Object> host = ScriptMap.cast(boundary.enterToChange(new java.util.HashMap<>()));
        assertThatThrownBy(() -> of(1).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> e), Made.supplier(() -> ScriptMap.cast(host)), ScriptCollectors.collectorsToList(values)))).isInstanceOf(SecurityException.class).hasMessageContaining("map of the application");
    }

    /** Also if nothing more is wanted, as in Java. */
    @Test
    void anInnerStreamIsUsedOnce() {
        Stream<Object> java = Stream.of(9);
        assertThatThrownBy(() -> Stream.of(1).mapMulti((e, results) -> {
            results.accept(1);
            results.accept(2);
        }).flatMap(e -> java).limit(1).toList()).isInstanceOf(IllegalStateException.class);
        Stream<Object> ours = of(9);
        assertThatThrownBy(() -> of(1).mapMulti(Made.biConsumer((e, results) -> {
            results.accept(1);
            results.accept(2);
        })).flatMap(Made.function(e -> ours)).limit(1).toList()).isInstanceOf(IllegalStateException.class);
    }

    /** An {@code Integer} takes 16 bytes, a {@code Long} or {@code Double} 24. */
    @Test
    void whatABoxedNumberTakes() {
        long before = values.meter.memoryLeft();
        ScriptStreams.longStreamRange(values, 1_000, 11_000).boxed().count();
        assertThat(before - values.meter.memoryLeft()).isBetween(240_000L, 245_000L);
        before = values.meter.memoryLeft();
        ScriptStreams.intStreamRange(values, 1_000, 11_000).boxed().count();
        assertThat(before - values.meter.memoryLeft()).isBetween(160_000L, 165_000L);
    }

    /** One that a filter leaves out says yes, but that is no answer to whether more is wanted. */
    @Test
    void theEndIsFinalWithinMapMulti() {
        assertThat(endless(values).mapMulti(Made.biConsumer((e, results) -> {
            results.accept(1);
            results.accept(2);
        })).filter(Made.predicate(e -> e.equals(1))).limit(1).count()).isEqualTo(1);
    }

    @Test
    void closingManyNeedsNoStack() {
        List<Object> closed = new ArrayList<>();
        Stream<Object> all = closing(closed, "first", 1);
        for (int i = 0; i < 20_000; i++) {all = ScriptStreams.streamConcat(values, all, of(1));}
        Stream<Object> inner = all;
        assertOver(Limit.DEPTH, () -> of(1).flatMap(Made.function(e -> inner)).count());
        assertThat(closed).containsExactly("first");
    }

    @Test
    void theHostCannotPushAfterTheEnd() {
        List<Predicate<Object>> kept = new ArrayList<>();
        Stream<?> host = (Stream<?>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Stream.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("sequential")) {return proxy;}
            if (method.getName().equals("anyMatch")) {
                Predicate<Object> test = ScriptMap.cast(arguments[0]);
                kept.add(test);
                return test.test(1);
            }
            throw new AssertionError(method);
        });
        List<Object> seen = new ArrayList<>();
        this.<Stream<Object>>enter(host).forEach(Made.consumer(seen::add));
        assertThat(kept.get(0).test(2)).isTrue();
        assertThat(seen).containsExactly(1);
    }

    @Test
    void theClockIsReadForEachElementOfTheHost() {
        long[]   now   = {0};
        Meter    meter = Meter.open(Limits.DEFAULT.withTime(java.time.Duration.ofNanos(10)), null, () -> now[0]);
        Boundary own   = new Boundary(new Values(meter, Others.REFUSE), 20);
        Stream<Object> stream = ScriptMap.cast(own.enter(Stream.generate(() -> now[0]++)));
        assertOver(Limit.TIME, stream::count);
        assertThat(now[0]).isLessThan(15);
    }

    @Test
    void nothingLeaves() {
        for (Object object : List.of(of(1), ScriptStreams.intStreamEmpty(values), ScriptCollectors.collectorsToList(values), Stream.of(1), group())) {
            for (Executable code : List.<Executable>of(() -> boundary.result(object), () -> boundary.argument(object, Object.class), () -> boundary.store(object, Object.class), () -> boundary.key(object), () -> boundary.result(list(object)))) {
                assertThatThrownBy(code::execute).isInstanceOf(SecurityException.class).hasMessageContaining("an unfinished group");
            }
        }
    }

    /** What {@code groupingBy} has in the map of the script until the end. */
    private Object group() {
        Map<Object, Object> map = ScriptCollections.newHashMap(values);
        List<Object>        got = new ArrayList<>();
        of(1, 2).collect(ScriptCollectors.collectorsGroupingBy(values, Made.function(e -> {
            got.addAll(map.values());
            return 1;
        }), Made.supplier(() -> ScriptMap.cast(map)), ScriptCollectors.collectorsCounting(values)));
        assertThat(got).hasSize(1);
        return got.get(0);
    }

    /** Functions, comparators and collectors that a script did not make are refused before anything is called. */
    @Test
    void nothingOfTheHostIsCalled() throws Exception {
        int count = 0;
        for (Class<?> type : List.of(Stream.class, IntStream.class, LongStream.class, DoubleStream.class)) {
            for (Method method : type.getMethods()) {
                if (Modifier.isStatic(method.getModifiers()) || Arrays.stream(method.getParameterTypes()).noneMatch(ScriptStreamsTest::isFunction) || Set.of("onClose", "gather").contains(method.getName())) {continue;}
                BaseStream<?, ?> stream = type == Stream.class ? of(1, 2) : type == IntStream.class ? ScriptStreams.intStreamOf(values, 1) : type == LongStream.class ? ScriptStreams.longStreamOf(values, 1) : ScriptStreams.doubleStreamOf(values, 1);
                Class<? extends Exception> expected = method.getName().equals("toArray") ? UnsupportedOperationException.class : SecurityException.class;
                assertThatThrownBy(() -> method.invoke(stream, hosts(method, 0))).as(method.toString()).hasCauseInstanceOf(expected);
                count++;
            }
        }
        for (Class<?> type : List.of(ScriptStreams.class, ScriptCollectors.class)) {
            for (Method method : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers()) || Arrays.stream(method.getParameterTypes()).noneMatch(t -> isFunction(t) || BaseStream.class.isAssignableFrom(t))) {continue;}
                Object[] arguments = hosts(method, 1);
                arguments[0] = values;
                assertThatThrownBy(() -> method.invoke(null, arguments)).as(method.toString()).hasCauseInstanceOf(SecurityException.class);
                count++;
            }
        }
        assertThat(count).isGreaterThan(120);
    }

    private static boolean isFunction(Class<?> type) {
        return type.isInterface() && !BaseStream.class.isAssignableFrom(type) && type != CharSequence.class;
    }

    private static Object[] hosts(Method method, int from) {
        Object[] result = new Object[method.getParameterCount()];
        for (int i = from; i < result.length; i++) {
            Class<?> type = method.getParameterTypes()[i];
            result[i] = type == int.class ? (Object) 1 : type == long.class ? (Object) 1L : type == double.class ? (Object) 1.0 : !type.isInterface() ? "a" : Proxy.newProxyInstance(ScriptStreamsTest.class.getClassLoader(), new Class<?>[] {type}, (proxy, m, a) -> {
                if (m.getName().equals("getClass") || m.getDeclaringClass() == Object.class) {return "host";}
                throw new AssertionError("called " + m);
            });
        }
        return result;
    }

    /** A default method of the JDK would not be charged, and could give a stream of the JDK. What a script cannot call throws. */
    @Test
    void eachMethodIsOurOwn() throws Exception {
        for (Class<?> type : List.of(ScriptStream.class, ScriptIntStream.class, ScriptLongStream.class, ScriptDoubleStream.class, ScriptCollector.class)) {
            Class<?> java = type == ScriptCollector.class ? Collector.class : type.getInterfaces()[0];
            for (Method method : java.getMethods()) {
                if (Modifier.isStatic(method.getModifiers()) || method.getName().equals("gather")) {continue;} // newer than Java 17, so not in the list
                Method ours = type.getMethod(method.getName(), method.getParameterTypes());
                assertThat(ours.getDeclaringClass().getPackage()).as(method.toString()).isEqualTo(type.getPackage());
            }
        }
        for (Supplier<BaseStream<?, ?>> make : List.<Supplier<BaseStream<?, ?>>>of(() -> of(1), () -> ScriptStreams.intStreamOf(values, 1), () -> ScriptStreams.longStreamOf(values, 1L), () -> ScriptStreams.doubleStreamOf(values, 1.0))) {
            BaseStream<?, ?> stream = make.get();
            for (Executable code : List.<Executable>of(stream::iterator, stream::spliterator, stream::isParallel, stream::parallel, stream::sequential, stream::close, () -> stream.onClose(() -> {}))) {
                assertThatThrownBy(code::execute).isInstanceOf(UnsupportedOperationException.class);
            }
            assertThat(ScriptObjects.receiver(stream)).isSameAs(stream);
        }
        assertThatThrownBy(() -> of(1).collect(Collectors.toList())).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> ScriptStreams.chars(values, new StringBuilder("a"))).isInstanceOf(SecurityException.class);
        assertThat(ScriptStreams.datesUntil(values, LocalDate.of(2024, 1, 1), LocalDate.MAX).findFirst()).contains(LocalDate.of(2024, 1, 1));
    }
}
