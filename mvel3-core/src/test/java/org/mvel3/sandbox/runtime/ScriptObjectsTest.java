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
import java.util.function.Function;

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
}
