package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The limits that every policy has. */
class LimitsTest {

    @Test
    void theDefaultsAreThoseOfTheDesign() {
        Limits limits = Limits.DEFAULT;

        assertThat(limits.steps()).isEqualTo(1_000_000);
        assertThat(limits.depth()).isEqualTo(256);
        assertThat(limits.hostDepth()).isEqualTo(200);
        assertThat(limits.time()).isEqualTo(Duration.ofSeconds(1));
        assertThat(limits.allocatedBytes()).isEqualTo(64 * 1024 * 1024);
        assertThat(limits.compileTime()).isEqualTo(Duration.ofSeconds(5));
        assertThat(limits.sourceLength()).isEqualTo(64 * 1024);
        assertThat(limits.tokens()).isEqualTo(20_000);
        assertThat(limits.resultDepth()).isEqualTo(100);
        assertThat(limits.treeDepth()).isEqualTo(200);
        assertThat(limits.constantLength()).isEqualTo(1024 * 1024);
        assertThat(limits.numberDigits()).isEqualTo(1_000);
        assertThat(limits.numberScale()).isEqualTo(10_000);
        assertThat(limits.numberTextLength()).isEqualTo(1_000);
    }

    @Test
    void oneLimitChangesAndTheOthersStay() {
        Limits limits = Limits.DEFAULT.withSteps(5_000);

        assertThat(limits.steps()).isEqualTo(5_000);
        assertThat(limits.withSteps(Limits.DEFAULT.steps())).isEqualTo(Limits.DEFAULT);
        assertThat(limits.withTime(Duration.ofMillis(50)).withDepth(20, 10).withAllocatedBytes(7).withResultDepth(3).withNumbers(4, 5, 6)
                         .withSource(Duration.ofMillis(8), 9, 11, 12, 13))
                .isEqualTo(new Limits(5_000, 20, 10, Duration.ofMillis(50), 7, Duration.ofMillis(8), 9, 11, 12, 13, 4, 5, 6, 3));
    }

    @Test
    void aLimitOfZeroIsRefused() {
        assertThatThrownBy(() -> Limits.DEFAULT.withSteps(0)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("steps");
        assertThatThrownBy(() -> Limits.DEFAULT.withTime(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("time");
        assertThatThrownBy(() -> Limits.DEFAULT.withNumbers(-1, 1, 1)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("numberDigits");
    }

    @Test
    void membersOfTheHostCannotGoDeeperThanTheScript() {
        assertThatThrownBy(() -> Limits.DEFAULT.withDepth(100, 101)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("hostDepth");
    }
}
