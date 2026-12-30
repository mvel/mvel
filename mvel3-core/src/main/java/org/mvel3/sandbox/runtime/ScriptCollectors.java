package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Collector;
import java.util.stream.Stream;

import static org.mvel3.sandbox.runtime.ScriptMap.cast;
import static org.mvel3.sandbox.runtime.ScriptObjects.function;

/** What is called for the methods of {@link java.util.stream.Collectors}. They give our collections. */
public final class ScriptCollectors {

    private ScriptCollectors() {}

    private static <T, R> Collector<T, ?, R> make(Values values, Supplier<?> start, BiConsumer<Object, Object> add, UnaryOperator<Object> finish) {
        return cast(new ScriptCollector(values, start, add, finish, false));
    }

    /** One that collects in what comes out. That can be in a map of the script meanwhile, so {@code add} has to check it. */
    private static <T, R> Collector<T, ?, R> direct(Values values, Supplier<?> start, BiConsumer<Object, Object> add) {
        return cast(new ScriptCollector(values, start, add, all -> all, true));
    }

    /** Around another one, whose state it uses. */
    private static <T, R> Collector<T, ?, R> around(Values values, ScriptCollector inner, BiConsumer<Object, Object> add) {
        return cast(new ScriptCollector(values, inner::start, add, inner::finish, inner.isDirect));
    }

    private static void addTo(Object collection, Object element) {
        ScriptMap.<Collection<Object>>cast(ScriptCollection.known((Collection<?>) collection)).add(element);
    }

    private static Map<Object, Object> map(Object map) {
        return cast(ScriptMap.known((Map<?, ?>) map));
    }

    private static ScriptCollector known(Values values, Collector<?, ?, ?> collector) {
        return ScriptCollector.known(values, Objects.requireNonNull(collector));
    }

    // Collections

    public static <T, C extends Collection<T>> Collector<T, ?, C> collectorsToCollection(Values values, Supplier<C> factory) {
        function(factory);
        return direct(values, () -> ScriptCollection.known(factory.get()), ScriptCollectors::addTo);
    }

    private static <T, R> Collector<T, ?, R> toList(Values values, UnaryOperator<Object> finish) {
        return make(values, () -> new ScriptArrayList<>(values), ScriptCollectors::addTo, finish);
    }

    public static <T> Collector<T, ?, List<T>> collectorsToList(Values values) {
        return direct(values, () -> new ScriptArrayList<>(values), ScriptCollectors::addTo);
    }

    public static <T> Collector<T, ?, Set<T>> collectorsToSet(Values values) {
        return direct(values, () -> new ScriptHashSet<>(values), ScriptCollectors::addTo);
    }

    public static <T> Collector<T, ?, List<T>> collectorsToUnmodifiableList(Values values) {
        return toList(values, all -> ScriptCollections.listCopyOf(values, ScriptMap.<List<Object>>cast(all)));
    }

    public static <T> Collector<T, ?, Set<T>> collectorsToUnmodifiableSet(Values values) {
        return toList(values, all -> ScriptCollections.setCopyOf(values, ScriptMap.<List<Object>>cast(all)));
    }

    // Texts

    public static Collector<CharSequence, ?, String> collectorsJoining(Values values) {
        return collectorsJoining(values, "", "", "");
    }

    public static Collector<CharSequence, ?, String> collectorsJoining(Values values, CharSequence separator) {
        return collectorsJoining(values, separator, "", "");
    }

    public static Collector<CharSequence, ?, String> collectorsJoining(Values values, CharSequence separator, CharSequence before, CharSequence after) {
        String between = text(separator);
        String first   = text(before);
        String last    = text(after);
        class Joined {
            final Text out = new Text(values.meter).add(first);
            boolean isStarted;
        }
        return make(values, Joined::new, (state, element) -> {
            Joined joined = (Joined) state;
            if (joined.isStarted) {joined.out.add(between);}
            joined.isStarted = true;
            joined.out.add(element == null ? "null" : text((CharSequence) element));
        }, state -> ((Joined) state).out.add(last).toString());
    }

    private static String text(CharSequence text) {
        return (String) ScriptObjects.value(Objects.requireNonNull(text));
    }

    // Numbers

    public static <T> Collector<T, ?, Long> collectorsCounting(Values values) {
        return make(values, () -> new long[1], (count, element) -> ((long[]) count)[0]++, count -> ((long[]) count)[0]);
    }

    public static <T> Collector<T, ?, Integer> collectorsSummingInt(Values values, ToIntFunction<? super T> function) {
        function(function);
        return make(values, () -> new int[1], (sum, element) -> ((int[]) sum)[0] += function.applyAsInt(cast(element)), sum -> ((int[]) sum)[0]);
    }

    public static <T> Collector<T, ?, Long> collectorsSummingLong(Values values, ToLongFunction<? super T> function) {
        function(function);
        return make(values, () -> new long[1], (sum, element) -> ((long[]) sum)[0] += function.applyAsLong(cast(element)), sum -> ((long[]) sum)[0]);
    }

    public static <T> Collector<T, ?, Double> collectorsSummingDouble(Values values, ToDoubleFunction<? super T> function) {
        return statistics(values, function, DoubleSummaryStatistics::getSum);
    }

    public static <T> Collector<T, ?, Double> collectorsAveragingInt(Values values, ToIntFunction<? super T> function) {
        function(function);
        return average(values, element -> function.applyAsInt(cast(element)));
    }

    public static <T> Collector<T, ?, Double> collectorsAveragingLong(Values values, ToLongFunction<? super T> function) {
        function(function);
        return average(values, element -> function.applyAsLong(cast(element)));
    }

    private static <T> Collector<T, ?, Double> average(Values values, ToLongFunction<Object> function) {
        return make(values, () -> new long[2], (state, element) -> {
            long[] sum = (long[]) state;
            sum[0] += function.applyAsLong(element);
            sum[1]++;
        }, state -> {
            long[] sum = (long[]) state;
            return sum[1] == 0 ? 0.0 : (double) sum[0] / sum[1];
        });
    }

    public static <T> Collector<T, ?, Double> collectorsAveragingDouble(Values values, ToDoubleFunction<? super T> function) {
        return statistics(values, function, DoubleSummaryStatistics::getAverage);
    }

    /** Rounds like the streams of Java. */
    private static <T> Collector<T, ?, Double> statistics(Values values, ToDoubleFunction<? super T> function, ToDoubleFunction<DoubleSummaryStatistics> result) {
        function(function);
        return make(values, DoubleSummaryStatistics::new, (all, element) -> ((DoubleSummaryStatistics) all).accept(function.applyAsDouble(cast(element))), all -> result.applyAsDouble((DoubleSummaryStatistics) all));
    }

    // One of all

    public static <T> Collector<T, ?, Optional<T>> collectorsMinBy(Values values, Comparator<? super T> order) {
        function(order);
        return reducing(values, (l, r) -> order.compare(cast(l), cast(r)) <= 0 ? l : r);
    }

    public static <T> Collector<T, ?, Optional<T>> collectorsMaxBy(Values values, Comparator<? super T> order) {
        function(order);
        return reducing(values, (l, r) -> order.compare(cast(l), cast(r)) >= 0 ? l : r);
    }

    public static <T> Collector<T, ?, Optional<T>> collectorsReducing(Values values, BinaryOperator<T> function) {
        return reducing(values, cast(function(function)));
    }

    private static <T> Collector<T, ?, Optional<T>> reducing(Values values, BinaryOperator<Object> function) {
        class Reduced {
            Object  value;
            boolean isFound;
        }
        return make(values, Reduced::new, (state, element) -> {
            Reduced reduced = (Reduced) state;
            reduced.value   = reduced.isFound ? function.apply(reduced.value, element) : element;
            reduced.isFound = true;
        }, state -> Optional.ofNullable(((Reduced) state).value));
    }

    public static <T> Collector<T, ?, T> collectorsReducing(Values values, T first, BinaryOperator<T> function) {
        return reducing(values, first, element -> element, cast(function(function)));
    }

    public static <T, U> Collector<T, ?, U> collectorsReducing(Values values, U first, Function<? super T, ? extends U> mapper, BinaryOperator<U> function) {
        function(mapper);
        return reducing(values, first, cast(mapper), cast(function(function)));
    }

    private static <T, U> Collector<T, ?, U> reducing(Values values, Object first, Function<Object, Object> mapper, BinaryOperator<Object> function) {
        return make(values, () -> new Object[] {first}, (state, element) -> {
            Object[] result = (Object[]) state;
            result[0] = function.apply(result[0], mapper.apply(element));
        }, state -> ((Object[]) state)[0]);
    }

    // Around other collectors

    public static <T, U, A, R> Collector<T, ?, R> collectorsMapping(Values values, Function<? super T, ? extends U> function, Collector<? super U, A, R> next) {
        function(function);
        ScriptCollector inner = known(values, next);
        return around(values, inner, (state, element) -> inner.add(state, function.apply(cast(element))));
    }

    public static <T, A, R> Collector<T, ?, R> collectorsFiltering(Values values, Predicate<? super T> filter, Collector<? super T, A, R> next) {
        function(filter);
        ScriptCollector inner = known(values, next);
        return around(values, inner, (state, element) -> {
            if (filter.test(cast(element))) {inner.add(state, element);}
        });
    }

    public static <T, U, A, R> Collector<T, ?, R> collectorsFlatMapping(Values values, Function<? super T, ? extends Stream<? extends U>> function, Collector<? super U, A, R> next) {
        function(function);
        ScriptCollector inner = known(values, next);
        return around(values, inner, (state, element) -> {
            Stream<?> stream = function.apply(cast(element));
            if (stream == null) {return;}
            Pipe pipe = Pipe.known(values, stream);
            pipe.runAndClose(() -> pipe.forEach((Object each) -> inner.add(state, each)));
        });
    }

    public static <T, A, R, RR> Collector<T, A, RR> collectorsCollectingAndThen(Values values, Collector<T, A, R> first, Function<R, RR> function) {
        ScriptCollector inner = known(values, first);
        function(function);
        return cast(make(values, inner::start, inner::add, state -> function.apply(cast(inner.finish(state)))));
    }

    public static <T, R1, R2, R> Collector<T, ?, R> collectorsTeeing(Values values, Collector<? super T, ?, R1> left, Collector<? super T, ?, R2> right, BiFunction<? super R1, ? super R2, R> function) {
        ScriptCollector l = known(values, left);
        ScriptCollector r = known(values, right);
        function(function);
        return make(values, () -> new Object[] {l.start(), r.start()}, (state, element) -> {
            l.add(((Object[]) state)[0], element);
            r.add(((Object[]) state)[1], element);
        }, state -> function.apply(cast(l.finish(((Object[]) state)[0])), cast(r.finish(((Object[]) state)[1]))));
    }

    // Groups

    /**
     * Holds what another collector has so far, while that has to be in a map which the script may have made. The script could take it out, put it in again under other keys, or give it to another collector. So
     * each belongs to one run, and is finished once. After an exception it can stay in the map, and is of no use there.
     */
    static final class Group {
        private final Groups run;
        private final Object state;
        private boolean      isFinished;

        private Group(Groups run, Object state) {
            this.run   = run;
            this.state = state;
        }
    }

    /** What {@code groupingBy} works with if there is something to do at the end of each group. */
    private static final class Groups {
        private final Map<Object, Object>                map;
        private final ScriptCollector                    inner;
        private final Function<Object, Object>           open  = (Function<Object, Object> & ScriptMade) key -> newGroup();
        private final BiFunction<Object, Object, Object> close = (BiFunction<Object, Object, Object> & ScriptMade) (key, group) -> finish(group);

        Groups(Map<Object, Object> map, ScriptCollector inner) {
            this.map   = map;
            this.inner = inner;
        }

        private Group newGroup() {
            return new Group(this, inner.start());
        }

        private Group known(Object value) {
            Group group = (Group) value;
            if (group.run != this || group.isFinished) {throw new IllegalStateException("The map was changed while groups were collected in it");}
            return group;
        }

        void add(Object key, Object element) {
            inner.add(known(map.computeIfAbsent(key, open)).state, element);
        }

        private Object finish(Object value) {
            Group group = known(value);
            group.isFinished = true;
            return inner.finish(group.state);
        }

        Object finish() {
            map.replaceAll(close);
            return map;
        }
    }

    public static <T, K> Collector<T, ?, Map<K, List<T>>> collectorsGroupingBy(Values values, Function<? super T, ? extends K> function) {
        return collectorsGroupingBy(values, function, collectorsToList(values));
    }

    public static <T, K, A, D> Collector<T, ?, Map<K, D>> collectorsGroupingBy(Values values, Function<? super T, ? extends K> function, Collector<? super T, A, D> next) {
        return groupingBy(values, function, () -> new ScriptHashMap<>(values), next);
    }

    public static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> collectorsGroupingBy(Values values, Function<? super T, ? extends K> function, Supplier<M> factory, Collector<? super T, A, D> next) {
        function(factory);
        return groupingBy(values, function, factory::get, next);
    }

    /** What is put into a map of the host is copied, so nothing could be added to a group any more. */
    private static Map<Object, Object> mapOfScript(Map<?, ?> map) {
        if (ScriptMap.known(map) instanceof HostView) {throw new SecurityException("Elements cannot be collected in a map of the application");}
        return cast(map);
    }

    private static <T, R> Collector<T, ?, R> groupingBy(Values values, Function<? super T, ?> function, Supplier<Map<?, ?>> factory, Collector<?, ?, ?> next) {
        function(function);
        ScriptCollector inner = known(values, next);
        if (inner.isDirect) {
            Function<Object, Object> open = (Function<Object, Object> & ScriptMade) key -> inner.start();
            return direct(values, () -> mapOfScript(factory.get()), (state, element) -> inner.add(map(state).computeIfAbsent(key(function, element), open), element));
        }
        return make(values, () -> new Groups(mapOfScript(factory.get()), inner), (state, element) -> ((Groups) state).add(key(function, element), element), state -> ((Groups) state).finish());
    }

    private static <T> Object key(Function<? super T, ?> function, Object element) {
        return Objects.requireNonNull(function.apply(cast(element)), "element cannot be mapped to a null key");
    }

    public static <T> Collector<T, ?, Map<Boolean, List<T>>> collectorsPartitioningBy(Values values, Predicate<? super T> filter) {
        return collectorsPartitioningBy(values, filter, collectorsToList(values));
    }

    public static <T, D, A> Collector<T, ?, Map<Boolean, D>> collectorsPartitioningBy(Values values, Predicate<? super T> filter, Collector<? super T, A, D> next) {
        function(filter);
        ScriptCollector inner = known(values, next);
        return make(values, () -> new Object[] {inner.start(), inner.start()}, (state, element) -> inner.add(((Object[]) state)[filter.test(cast(element)) ? 0 : 1], element), state -> {
            Object ofTrue  = inner.finish(((Object[]) state)[0]);
            Object ofFalse = inner.finish(((Object[]) state)[1]);
            return new FixedMap<>(values, new Object[] {false, ofFalse, true, ofTrue}, false, true);
        });
    }

    // Maps

    /** @param finish null if the map is what comes out */
    private static <T, R> Collector<T, ?, R> collectInMap(Values values, Supplier<?> start, BiConsumer<Object, Object> add, UnaryOperator<Object> finish) {
        return finish == null ? direct(values, start, add) : make(values, start, add, finish);
    }

    private static <T, R> Collector<T, ?, R> toMap(Values values, Function<? super T, ?> keys, Function<? super T, ?> elements, UnaryOperator<Object> finish) {
        function(keys);
        function(elements);
        return collectInMap(values, () -> new ScriptHashMap<>(values), (state, element) -> {
            Object key   = keys.apply(cast(element));
            Object value = Objects.requireNonNull(elements.apply(cast(element)));
            if (map(state).putIfAbsent(key, value) != null) {throw ScriptErrors.newIllegalStateException(values, "Duplicate key. A third argument can say how to merge the values");}
        }, finish);
    }

    private static <T, R> Collector<T, ?, R> toMap(Values values, Function<? super T, ?> keys, Function<? super T, ?> elements, BinaryOperator<?> merge, Supplier<Map<?, ?>> factory, UnaryOperator<Object> finish) {
        function(keys);
        function(elements);
        BinaryOperator<Object> merging = cast(function(merge));
        return collectInMap(values, factory, (state, element) -> {
            Object key   = keys.apply(cast(element));
            Object value = elements.apply(cast(element));
            map(state).merge(key, Objects.requireNonNull(value), merging);
        }, finish);
    }

    private static Object fixed(Values values, Object map) {
        return ScriptCollections.mapCopyOf(values, ScriptMap.<Map<Object, Object>>cast(map));
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> collectorsToMap(Values values, Function<? super T, ? extends K> keys, Function<? super T, ? extends U> elements) {
        return toMap(values, keys, elements, null);
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> collectorsToMap(Values values, Function<? super T, ? extends K> keys, Function<? super T, ? extends U> elements, BinaryOperator<U> merge) {
        return toMap(values, keys, elements, merge, () -> new ScriptHashMap<>(values), null);
    }

    public static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> collectorsToMap(Values values, Function<? super T, ? extends K> keys, Function<? super T, ? extends U> elements, BinaryOperator<U> merge, Supplier<M> factory) {
        function(factory);
        return toMap(values, keys, elements, merge, () -> ScriptMap.known(factory.get()), null);
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> collectorsToUnmodifiableMap(Values values, Function<? super T, ? extends K> keys, Function<? super T, ? extends U> elements) {
        return toMap(values, keys, elements, map -> fixed(values, map));
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> collectorsToUnmodifiableMap(Values values, Function<? super T, ? extends K> keys, Function<? super T, ? extends U> elements, BinaryOperator<U> merge) {
        return toMap(values, keys, elements, merge, () -> new ScriptHashMap<>(values), map -> fixed(values, map));
    }
}
