package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScriptObjectsTest {

    /** The JDK would call its {@code addTo}. */
    enum HostUnit implements TemporalUnit {
        ONE;

        @Override
        public Duration getDuration() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public boolean isDurationEstimated() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public boolean isDateBased() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public boolean isTimeBased() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public <R extends Temporal> R addTo(R temporal, long amount) {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public long between(Temporal start, Temporal end) {
            throw new AssertionError("code of the host was called");
        }
    }

    static class HostDecimal extends BigDecimal {
        private static final long serialVersionUID = 1L;

        HostDecimal() {
            super(1);
        }
    }

    private final Values values = ValuesTest.values(Limits.DEFAULT);

    @Test
    void onlyValuesOfJavaAreValues() {
        for (Object value : new Object[] {null, "a", 1, BigDecimal.ONE, LocalDate.MIN, Duration.ZERO, ZoneId.of("Europe/London"), ZoneId.of("Z"), ChronoUnit.DAYS}) {
            assertThat(ScriptObjects.value(value)).isSameAs(value);
        }
        for (Object other : List.of(HostUnit.ONE, new HostDecimal(), new StringBuilder(), new ArrayList<>(), new Object(), new int[0])) {
            assertThatThrownBy(() -> ScriptObjects.value(other)).isInstanceOf(SecurityException.class);
        }
    }

    @Test
    void onlyWhatTheScriptMadeIsCalled() {
        Function<Object, Object> made = Made.function(x -> x);
        Function<Object, Object> host = x -> x;
        assertThat(ScriptObjects.function(made)).isSameAs(made);
        assertThat(ScriptObjects.<Object>function(ScriptComparators.naturalOrder(values))).isNotNull();
        assertThatThrownBy(() -> ScriptObjects.function(host)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> ScriptObjects.function(null)).isInstanceOf(NullPointerException.class);

        List<Object>             list = ScriptCollections.listOf(values, 1, 2);
        Map<Object, Object>      map  = ScriptCollections.newHashMap(values);
        Comparator<Object>       order = (l, r) -> {
            throw new AssertionError("code of the host was called");
        };
        for (Runnable code : List.<Runnable>of(() -> list.forEach(e -> {}), () -> list.sort(order), () -> map.computeIfAbsent(1, host), () -> map.forEach((k, v) -> {}), () -> ScriptCollections.min(values, list, order),
                                               () -> ScriptCollections.newTreeMap(values, order), () -> ScriptComparators.reversed(values, order), () -> ScriptComparators.comparing(values, host), () -> list.iterator().forEachRemaining(e -> {}),
                                               () -> ScriptComparators.nullsFirst(values, order), () -> ScriptComparators.comparingByKey(values, order))) {
            assertThatThrownBy(code::run).isInstanceOf(SecurityException.class);
        }
    }

    @Test
    void aReceiverIsOneOfOursOrAValue() {
        List<Object> list = ScriptCollections.listOf(values, 1);
        for (Object ours : new Object[] {null, list, list.iterator(), ScriptCollections.newHashMap(values), Made.function(x -> x), "a", 1}) {assertThat(ScriptObjects.receiver(ours)).isSameAs(ours);}
        for (Object other : List.of(List.of(1), List.of(1).iterator(), Map.of(), HostUnit.ONE, new HostDecimal())) {
            assertThatThrownBy(() -> ScriptObjects.receiver(other)).isInstanceOf(SecurityException.class);
        }
    }

    private static Object outcome(Supplier<Object> code) {
        try {
            return code.get();
        } catch (RuntimeException e) {
            return e.getClass();
        }
    }

    @Test
    void objectsBehavesAsInJava() {
        Object[] all = {null, 1, 1L, "a", "b", 2.0, new int[] {1}, new int[] {1}, new int[] {2}, new long[] {1}, new Object[] {1, new int[] {1}}, new Object[] {1, new int[] {1}}, new Object[] {1, null}, new Integer[] {1}, new Object[] {1}, new Object[0]};
        for (Object left : all) {
            for (Object right : all) {
                assertThat(ScriptObjects.objectsEquals(values, left, right)).isEqualTo(Objects.equals(left, right));
                assertThat(ScriptObjects.objectsDeepEquals(values, left, right)).as("%s = %s", left, right).isEqualTo(Objects.deepEquals(left, right));
                assertThat(outcome(() -> ScriptObjects.equals(values, left, right))).isEqualTo(outcome(() -> left.equals(right)));
                Comparator<Object> byText = Made.comparator(Comparator.comparing(String::valueOf));
                assertThat(Integer.signum(ScriptObjects.objectsCompare(values, left, right, byText))).isEqualTo(Integer.signum(Objects.compare(left, right, byText)));
                Supplier<Object> other = Made.supplier(() -> right);
                assertThat(outcome(() -> ScriptObjects.objectsRequireNonNullElseGet(values, left, other))).isEqualTo(outcome(() -> Objects.requireNonNullElseGet(left, other)));
            }
            if (left != null && left.getClass().isArray()) {continue;}
            assertThat(ScriptObjects.objectsHashCode(values, left)).isEqualTo(Objects.hashCode(left));
            assertThat(ScriptObjects.objectsHash(values, left, "x", 3)).isEqualTo(Objects.hash(left, "x", 3));
            assertThat(ScriptObjects.objectsToString(values, left)).isEqualTo(Objects.toString(left));
            assertThat(ScriptObjects.objectsToString(values, left, "none")).isEqualTo(Objects.toString(left, "none"));
            assertThat(outcome(() -> ScriptObjects.hashCode(values, left))).isEqualTo(outcome(() -> left.hashCode()));
            assertThat(outcome(() -> ScriptObjects.toString(values, left))).isEqualTo(outcome(() -> left.toString()));
        }
        assertThat(ScriptObjects.objectsHash(values, (Object[]) null)).isEqualTo(Objects.hash((Object[]) null));
        assertThat(ScriptObjects.compareTo(values, 1, 2)).isNegative();
        assertThatThrownBy(() -> ScriptObjects.compareTo(values, null, 2)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ScriptObjects.objectsRequireNonNull(values, null, Made.supplier(() -> "mine"))).isInstanceOf(NullPointerException.class).hasMessage("mine");
        assertThatThrownBy(() -> ScriptObjects.objectsRequireNonNull(values, null, (Supplier<String>) null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void anArrayInsideItselfEnds() {
        Object[] left  = new Object[1];
        Object[] right = new Object[1];
        left[0]  = left;
        right[0] = right;
        MeterTest.assertOver(LimitReached.Limit.DEPTH, () -> ScriptObjects.objectsDeepEquals(values, left, right));
    }

    @Test
    void optionalBehavesAsInJava() {
        for (Optional<Object> optional : List.<Optional<Object>>of(Optional.empty(), Optional.of(1), Optional.of("a"))) {
            for (Object result : new Object[] {null, 1, "b"}) {
                Function<Object, Object>           to       = Made.function(x -> result);
                Function<Object, Optional<Object>> toOther  = Made.function(x -> result == null ? null : Optional.of(result));
                Supplier<Object>                   supplier = Made.supplier(() -> result);
                Supplier<Optional<Object>>         or       = Made.supplier(() -> result == null ? null : Optional.of(result));
                assertThat(ScriptObjects.map(values, optional, to)).isEqualTo(optional.map(to));
                assertThat(outcome(() -> ScriptObjects.flatMap(values, optional, toOther))).isEqualTo(outcome(() -> optional.flatMap(toOther)));
                assertThat(outcome(() -> ScriptObjects.or(values, optional, or))).isEqualTo(outcome(() -> optional.or(or)));
                assertThat(ScriptObjects.orElseGet(values, optional, supplier)).isEqualTo(optional.orElseGet(supplier));
            }
            Predicate<Object> isOne = Made.predicate(x -> x.equals(1));
            assertThat(ScriptObjects.filter(values, optional, isOne)).isEqualTo(optional.filter(isOne));
            Supplier<IllegalStateException> error = Made.supplier(() -> ScriptErrors.newIllegalStateException(values, "mine"));
            assertThat(outcome(() -> ScriptObjects.orElseThrow(values, optional, error))).isEqualTo(outcome(() -> optional.orElseThrow(error)));
            StringBuilder seen = new StringBuilder();
            ScriptObjects.ifPresent(values, optional, Made.consumer(seen::append));
            ScriptObjects.ifPresentOrElse(values, optional, Made.consumer(seen::append), Made.runnable(() -> seen.append("none")));
            assertThat(seen.toString()).isEqualTo(optional.isPresent() ? "" + optional.get() + optional.get() : "none");
            assertThatThrownBy(() -> ScriptObjects.map(values, optional, x -> x)).isInstanceOf(SecurityException.class);
            assertThatThrownBy(() -> ScriptObjects.ifPresentOrElse(values, optional, Made.consumer(x -> {}), () -> {})).as("asked before anything is called").isInstanceOf(SecurityException.class);
        }
    }

    @Test
    void optionalNumbersBehaveAsInJava() {
        StringBuilder seen = new StringBuilder();
        for (boolean isThere : new boolean[] {true, false}) {
            OptionalInt    i = isThere ? OptionalInt.of(1) : OptionalInt.empty();
            OptionalLong   l = isThere ? OptionalLong.of(1) : OptionalLong.empty();
            OptionalDouble d = isThere ? OptionalDouble.of(1) : OptionalDouble.empty();
            assertThat(ScriptObjects.orElseGet(values, i, Made.intSupplier(() -> 5))).isEqualTo(i.orElse(5));
            assertThat(ScriptObjects.orElseGet(values, l, Made.longSupplier(() -> 5))).isEqualTo(l.orElse(5));
            assertThat(ScriptObjects.orElseGet(values, d, Made.doubleSupplier(() -> 5))).isEqualTo(d.orElse(5));
            Runnable none = Made.runnable(() -> seen.append('-'));
            ScriptObjects.ifPresent(values, i, Made.intConsumer(seen::append));
            ScriptObjects.ifPresent(values, l, Made.longConsumer(seen::append));
            ScriptObjects.ifPresent(values, d, Made.doubleConsumer(seen::append));
            ScriptObjects.ifPresentOrElse(values, i, Made.intConsumer(seen::append), none);
            ScriptObjects.ifPresentOrElse(values, l, Made.longConsumer(seen::append), none);
            ScriptObjects.ifPresentOrElse(values, d, Made.doubleConsumer(seen::append), none);
            Supplier<IllegalStateException> error = Made.supplier(IllegalStateException::new);
            assertThat(outcome(() -> ScriptObjects.orElseThrow(values, i, error))).isEqualTo(isThere ? (Object) 1 : IllegalStateException.class);
            assertThat(outcome(() -> ScriptObjects.orElseThrow(values, l, error))).isEqualTo(isThere ? (Object) 1L : IllegalStateException.class);
            assertThat(outcome(() -> ScriptObjects.orElseThrow(values, d, error))).isEqualTo(isThere ? (Object) 1.0 : IllegalStateException.class);
        }
        assertThat(seen.toString()).isEqualTo("111.0111.0---");
    }

    @Test
    void constantsAreFoundByName() {
        assertThat(ScriptObjects.chronoUnitValueOf(values, "DAYS")).isEqualTo(ChronoUnit.DAYS);
        assertThat(ScriptObjects.monthValueOf(values, "MAY")).isEqualTo(java.time.Month.MAY);
        assertThat(ScriptObjects.dayOfWeekValueOf(values, "MONDAY")).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(ScriptObjects.roundingModeValueOf(values, "UP")).isEqualTo(java.math.RoundingMode.UP);
        assertThatThrownBy(() -> ScriptObjects.monthValueOf(values, "a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ScriptObjects.monthValueOf(values, "a".repeat(10_000))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ScriptObjects.monthValueOf(values, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void nullIsRefusedWhenItIsNeeded() {
        Values values = ValuesTest.values(Limits.DEFAULT);
        assertThat(ScriptObjects.<Object>orElseGet(values, Optional.of(1), null)).isEqualTo(1);
        ScriptObjects.ifPresent(values, Optional.empty(), null);
        ScriptObjects.ifPresentOrElse(values, Optional.of(1), Made.consumer(x -> {}), null);
        assertThatThrownBy(() -> ScriptObjects.orElseGet(values, Optional.empty(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ScriptObjects.filter(values, Optional.empty(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ScriptObjects.objectsRequireNonNull(values, null, "missing")).isInstanceOf(NullPointerException.class).hasMessage("missing");
    }
}
