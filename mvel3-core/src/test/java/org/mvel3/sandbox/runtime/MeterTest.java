package org.mvel3.sandbox.runtime;

import org.junit.jupiter.api.Test;
import org.mvel3.sandbox.Limits;
import org.mvel3.sandbox.runtime.LimitReached.Limit;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeterTest {

    private long now;

    private Meter meter(Limits limits) {
        return Meter.open(limits, null, () -> now);
    }

    static void assertOver(Limit limit, Runnable code) {
        assertThatThrownBy(code::run).isInstanceOfSatisfying(LimitReached.class, e -> assertThat(e.limit()).isEqualTo(limit));
    }

    @Test
    void theLastStepIsAllowedAndTheNextIsNot() {
        for (int limit : new int[] {1, 5, 1023, 1024, 1025, 5000}) {
            Meter one  = meter(Limits.DEFAULT.withSteps(limit));
            Meter many = meter(Limits.DEFAULT.withSteps(limit));

            for (int i = 0; i < limit; i++) {one.step();}
            many.steps(limit);

            assertThat(one.steps()).isEqualTo(limit);
            assertThat(many.steps()).isEqualTo(limit);
            assertOver(Limit.STEPS, one::step);
            assertOver(Limit.STEPS, () -> many.steps(1));
            assertThat(one.steps()).isEqualTo(limit);
        }
    }

    @Test
    void onceOverEachCallThrows() {
        Meter meter = meter(Limits.DEFAULT.withSteps(1));
        assertOver(Limit.STEPS, () -> meter.steps(2));

        assertOver(Limit.STEPS, meter::step);
        assertOver(Limit.STEPS, () -> meter.steps(0));
        assertOver(Limit.STEPS, () -> meter.memory(0));
        assertOver(Limit.STEPS, meter::enter);
        assertOver(Limit.STEPS, meter::check);
        assertThat(meter.over()).isEqualTo(Limit.STEPS);
    }

    @Test
    void hugeAndNegativeNumbersAreOver() {
        for (long n : new long[] {Long.MAX_VALUE, Long.MIN_VALUE, -1}) {
            Meter meter = meter(Limits.DEFAULT);
            meter.step();
            assertOver(Limit.STEPS, () -> meter.steps(n));
            assertOver(Limit.STEPS, () -> meter.steps(n));
            assertOver(Limit.MEMORY, () -> meter(Limits.DEFAULT).memory(n));
            assertOver(Limit.MEMORY, () -> meter(Limits.DEFAULT).object(Long.MAX_VALUE));
        }
    }

    @Test
    void theClockIsReadOnceForEachBlock() {
        Meter meter = meter(Limits.DEFAULT.withTime(Duration.ofNanos(10)));
        now = 11;

        meter.steps(1024);

        assertOver(Limit.TIME, meter::step);
        assertOver(Limit.TIME, meter::check);
    }

    @Test
    void theClockCanBeReadAtOnce() {
        Meter meter = meter(Limits.DEFAULT.withTime(Duration.ofNanos(10)));
        now = 10;
        meter.checkTime();
        now = 11;

        assertOver(Limit.TIME, meter::checkTime);
    }

    @Test
    void depthIsCountedUpAndDown() {
        Meter meter = meter(Limits.DEFAULT.withDepth(2, 1));

        meter.enter();
        meter.enter();
        meter.exit();
        meter.enter();

        assertOver(Limit.DEPTH, meter::enter);
    }

    /** They share a stack, also if a lambda of the outer script starts the next evaluation. */
    @Test
    void depthIsSharedWithTheOuterMeter() {
        Meter outer = meter(Limits.DEFAULT.withDepth(10, 1));
        int[] levels = {0};

        assertOver(Limit.DEPTH, () -> {
            while (true) {
                Meter inner = Meter.open(Limits.DEFAULT, outer, () -> now);
                for (int i = 0; i < 3; i++) {
                    inner.enter();
                    levels[0]++;
                }
                outer.enter();
                levels[0]++;
            }
        });

        assertThat(levels[0]).isEqualTo(10);
        Meter other = meter(Limits.DEFAULT.withDepth(2, 1));
        Meter inner = Meter.open(Limits.DEFAULT, other, () -> now);
        for (int i = 0; i < 100; i++) {
            inner.enter();
            inner.exit();
        }
        other.enter();
        other.enter();
        assertOver(Limit.DEPTH, inner::enter);
    }

    @Test
    void theStepsStayRightAfterAnotherLimit() {
        Meter outer = meter(Limits.DEFAULT);
        Meter inner = Meter.open(Limits.DEFAULT.withAllocatedBytes(10), outer, () -> now);
        inner.steps(5);
        assertOver(Limit.MEMORY, () -> inner.memory(11));

        assertThat(inner.steps()).isEqualTo(5);
        inner.close();
        assertThat(outer.steps()).isEqualTo(5);
    }

    @Test
    void memoryIsNeverGivenBack() {
        Meter meter = meter(Limits.DEFAULT.withAllocatedBytes(100));

        meter.memory(60);
        meter.object(3);

        assertOver(Limit.MEMORY, () -> meter.memory(1));
    }

    @Test
    void anotherThreadOrTheTimeAfterwardsIsRefused() {
        Meter meter = meter(Limits.DEFAULT);
        assertThatThrownBy(() -> CompletableFuture.runAsync(meter::step).join()).hasRootCauseInstanceOf(IllegalStateException.class)
                                                                               .hasStackTraceContaining("another thread");
        assertThat(meter.steps()).isZero();

        meter.close();
        meter.close();

        assertThatThrownBy(meter::step).isInstanceOf(IllegalStateException.class).hasMessageContaining("has ended");
        assertThatThrownBy(() -> meter.memory(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(meter::enter).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anInnerMeterHasWhatTheOuterOneHasLeft() {
        Meter outer = meter(Limits.DEFAULT.withSteps(3000).withAllocatedBytes(100).withDepth(3, 1).withTime(Duration.ofNanos(100)));
        outer.steps(1000);
        outer.memory(40);
        outer.enter();
        now = 60;

        assertOver(Limit.STEPS, () -> Meter.open(Limits.DEFAULT, outer, () -> now).steps(2001));
        assertOver(Limit.MEMORY, () -> Meter.open(Limits.DEFAULT, outer, () -> now).memory(61));
        assertOver(Limit.DEPTH, () -> {
            Meter inner = Meter.open(Limits.DEFAULT, outer, () -> now);
            for (int i = 0; i < 3; i++) {inner.enter();}
        });
        Meter late = Meter.open(Limits.DEFAULT, outer, () -> now);
        now = 101;
        assertOver(Limit.TIME, late::checkTime);
    }

    @Test
    void whatAnInnerMeterUsesIsChargedToTheOuterOne() {
        for (int used : new int[] {1, 1500, 2000}) {
            Meter outer = meter(Limits.DEFAULT.withSteps(3000).withAllocatedBytes(1000));
            outer.steps(1000);
            try (Meter inner = Meter.open(Limits.DEFAULT, outer, () -> now)) {
                for (int i = 0; i < used; i++) {inner.step();}
                inner.memory(900);
            }

            assertThat(outer.steps()).isEqualTo(1000 + used);
            assertOver(Limit.STEPS, () -> outer.steps(2001 - used));
            assertOver(Limit.STEPS, () -> outer.memory(1));
        }
    }

    @Test
    void anInnerMeterStopsWhenTheOuterOneIsUsedUpMeanwhile() {
        Meter outer = meter(Limits.DEFAULT.withSteps(3000));
        Meter inner = Meter.open(Limits.DEFAULT, outer, () -> now);
        outer.steps(2500); // the host called a lambda of the outer script

        assertOver(Limit.STEPS, () -> {
            for (int i = 0; i < 2 * 1024; i++) {inner.step();}
        });
        assertThat(inner.over()).isEqualTo(Limit.STEPS);
        assertThatCode(inner::close).doesNotThrowAnyException();
    }

    @Test
    void closingDoesNotHideWhyTheInnerOneEnded() {
        Meter outer = meter(Limits.DEFAULT.withSteps(10));

        assertThatThrownBy(() -> {
            try (Meter inner = Meter.open(Limits.DEFAULT, outer, () -> now)) {
                inner.steps(10);
                throw new IllegalArgumentException("mine");
            }
        }).hasMessage("mine").hasNoSuppressedExceptions();
        assertOver(Limit.STEPS, outer::step);
    }
}
