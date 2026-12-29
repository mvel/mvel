package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValuesTest {

    enum Size {
        SMALL, LARGE {
            @Override
            int factor() {
                return 2;
            }
        };

        int factor() {
            return 1;
        }
    }

    static class Plain {}

    record Host(String name) implements Comparable<Host> {
        @Override
        public int compareTo(Host other) {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public boolean equals(Object other) {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public int hashCode() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public String toString() {
            throw new AssertionError("code of the host was called");
        }
    }

    private static final class HostNumber extends BigDecimal {
        private static final long serialVersionUID = 1L;

        HostNumber() {
            super(1);
        }

        @Override
        public int hashCode() {
            throw new AssertionError("code of the host was called");
        }

        @Override
        public boolean equals(Object other) {
            throw new AssertionError("code of the host was called");
        }
    }

    private static final List<Object> SCALARS = List.of(
            "", "a", "b", "Aa", "BB", 1, 2, 1L, (short) 1, (byte) 1, 1.0, 1f, 0.0, -0.0, Double.NaN, 'a', true, false, BigInteger.ONE, BigInteger.TWO.pow(500), BigDecimal.ONE,
            new BigDecimal("1.0"), new UUID(1, 2), LocalDate.of(2026, 12, 29), LocalDateTime.of(2026, 12, 29, 1, 2), OffsetDateTime.of(2026, 1, 1, 1, 1, 1, 1, ZoneOffset.UTC),
            Duration.ofDays(1), Period.ofDays(1), ZoneId.of("Europe/London"), ZoneOffset.UTC, OptionalInt.of(1), Optional.empty(), Optional.of("a"), Optional.of(Optional.of(1)),
            Size.SMALL, Size.LARGE, new MathContext(5));

    /** Without the limit of time, as a machine can be slow or stand still. {@link MeterTest} tests that limit. */
    static Values values(Limits limits) {
        return new Values(Meter.open(limits.withTime(Duration.ofHours(1))), Others.REFUSE);
    }

    private final Values values = values(Limits.DEFAULT);

    @Test
    void scalarsBehaveAsInJava() {
        for (Object left : SCALARS) {
            assertThat(values.text(left)).isEqualTo(left.toString());
            if (!(left instanceof Enum) && !(left instanceof MathContext)) {assertThat(values.hash(left)).as("%s", left).isEqualTo(left.hashCode());}
            for (Object right : SCALARS) {
                assertThat(values.equal(left, right)).as("%s = %s", left, right).isEqualTo(left.equals(right));
                assertThat(outcome(() -> values.compare(left, right))).as("%s : %s", left, right).isEqualTo(outcome(() -> compare(left, right)));
            }
        }
        assertThat(values.equal(null, null)).isTrue();
        assertThat(values.equal(null, 1)).isFalse();
        assertThat(values.equal(1, null)).isFalse();
        assertThat(values.hash(null)).isZero();
        assertThat(values.text(null)).isEqualTo("null");
        assertThatThrownBy(() -> values.compare(null, 1)).isInstanceOf(NullPointerException.class);
    }

    @SuppressWarnings("unchecked")
    private static int compare(Object left, Object right) {
        return ((Comparable<Object>) left).compareTo(right);
    }

    static Object outcome(java.util.concurrent.Callable<?> code) {
        try {
            return code.call();
        } catch (Exception e) {
            return e.getClass();
        }
    }

    enum Named {
        ONE {
            @Override
            public String toString() {
                return "custom";
            }
        }
    }

    @Test
    void anEnumWithATextOfItsOwnNeedsAGrant() {
        assertThatThrownBy(() -> values.text(Named.ONE)).isInstanceOf(SecurityException.class).hasMessageContaining("toString is not granted");
    }

    @Test
    void theTextOfALambdaIsTheSameOnEachRun() {
        Runnable lambda = () -> {};
        assertThat(values.text(lambda)).isEqualTo(ValuesTest.class.getName() + "$$Lambda@1");
    }

    @Test
    void hashesAreTheSameOnEachRun() {
        assertThat(values.hash(Size.SMALL)).isEqualTo("SMALL".hashCode());
        assertThat(values.hash(new MathContext(5, RoundingMode.UP))).isEqualTo(5 + 59 * "UP".hashCode());
        Object first = new Plain();
        int[]  array = {};
        Runnable lambda = () -> {};
        assertThat(List.of(values.hash(first), values.hash(array), values.hash(lambda), values.hash(first))).containsExactly(1, 2, 3, 1);
    }

    @Test
    void objectsWithoutEqualsOfTheirOwnAreComparedByIdentity() {
        Plain one = new Plain();

        assertThat(values.equal(one, one)).isTrue();
        assertThat(values.equal(one, new Plain())).isFalse();
        assertThat(values.text(one)).isEqualTo(Plain.class.getName() + "@1");
        assertThat(values.equal(new int[0], new int[0])).isFalse();
    }

    @Test
    void codeOfTheHostDoesNotRunWithoutAGrant() {
        Host host = new Host("a");

        assertThatThrownBy(() -> values.equal(host, new Host("a"))).isInstanceOf(SecurityException.class).hasMessage(Host.class.getName() + ": equals is not granted");
        assertThatThrownBy(() -> values.hash(host)).isInstanceOf(SecurityException.class).hasMessageContaining("hashCode is not granted");
        assertThatThrownBy(() -> values.compare(host, host)).isInstanceOf(SecurityException.class).hasMessageContaining("compareTo is not granted");
        assertThatThrownBy(() -> values.text(host)).isInstanceOf(SecurityException.class).hasMessageContaining("toString is not granted");
        assertThatThrownBy(() -> values.hash(Optional.of(host))).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> values.hash(new HostNumber())).isInstanceOf(SecurityException.class);
        assertThat(values.equal("a", host)).isFalse();
        assertThat(values.equal(BigDecimal.ONE, new HostNumber())).isFalse();
        assertThatThrownBy(() -> values.compare(BigDecimal.ONE, new HostNumber())).isInstanceOf(ClassCastException.class);
    }

    @Test
    void anObjectOfTheHostCanAllowIt() {
        Values allowed = new Values(Meter.open(Limits.DEFAULT), new Others() {
            @Override
            public boolean equal(Object left, Object right) {
                return right instanceof Host r && ((Host) left).name.equals(r.name);
            }

            @Override
            public int hash(Object object) {
                return 7;
            }

            @Override
            public int compare(Object left, Object right) {
                return -1;
            }

            @Override
            public String text(Object object) {
                return "host";
            }
        });

        assertThat(allowed.equal(Optional.of(new Host("a")), Optional.of(new Host("a")))).isTrue();
        assertThat(allowed.hash(new Host("a"))).isEqualTo(7);
        assertThat(allowed.compare(new Host("a"), new Host("b"))).isEqualTo(-1);
        assertThat(allowed.text(Optional.of(new Host("a")))).isEqualTo("Optional[host]");
    }

    @Test
    void longTextsAndNumbersCostMore() {
        String     text   = "a".repeat(64_000);
        BigInteger number = BigInteger.ONE.shiftLeft(64_000 * 8);

        assertThat(steps(v -> v.equal(text, new String(text)))).isBetween(1000L, 1010L);
        assertThat(steps(v -> v.equal(text, text + "b"))).isEqualTo(1);
        assertThat(steps(v -> v.hash(text))).isBetween(1000L, 1010L);
        assertThat(steps(v -> v.compare(text, text + "b"))).isBetween(1000L, 1010L);
        assertThat(steps(v -> v.equal(number, number.add(BigInteger.ZERO).negate()))).isBetween(1000L, 1010L);
        MeterTest.assertOver(Limit.STEPS, () -> steps(v -> v.text(number)));
        assertThat(steps(v -> v.compare(BigDecimal.ONE, new BigDecimal("1E+1000000")))).as("Java sees from the scales which is larger").isLessThan(5);
        MeterTest.assertOver(Limit.MEMORY, () -> steps(v -> v.text(Optional.of("a".repeat(20_000_000)))));
    }

    static long steps(java.util.function.Consumer<Values> code) {
        Values values = values(Limits.DEFAULT);
        code.accept(values);
        return values.meter.steps();
    }

    @Test
    void sharedAndNestedPartsAreLimited() {
        Object deep = "x";
        for (int i = 0; i < 300; i++) {deep = Optional.of(deep);}
        Object nested = deep;

        MeterTest.assertOver(Limit.DEPTH, () -> values(Limits.DEFAULT).hash(nested));
        MeterTest.assertOver(Limit.DEPTH, () -> values(Limits.DEFAULT).text(nested));
    }
}
