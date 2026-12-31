package org.mvel3.bytecode;

import org.junit.jupiter.api.Test;
import org.mvel3.bytecode.ir.Ir;

import static org.assertj.core.api.Assertions.assertThat;

class SignalTest {

    private final Ir.JumpTarget target = new Ir.JumpTarget("loop");

    @Test void normalIsNormal() {
        assertThat(Signal.NORMAL.isNormal()).isTrue();
    }

    @Test void breakingCarriesTargetAndValue() {
        Signal s = Signal.breaking(target, 42);
        assertThat(s).isInstanceOf(Signal.Breaking.class);
        Signal.Breaking b = (Signal.Breaking) s;
        assertThat(b.target()).isSameAs(target);
        assertThat(b.value()).isEqualTo(42);
        assertThat(s.isNormal()).isFalse();
    }

    @Test void breakingWithoutValue() {
        Signal s = Signal.breaking(target);
        assertThat(((Signal.Breaking) s).value()).isNull();
    }

    @Test void continuingCarriesTarget() {
        Signal s = Signal.continuing(target);
        assertThat(s).isInstanceOf(Signal.Continuing.class);
        assertThat(((Signal.Continuing) s).target()).isSameAs(target);
        assertThat(s.isNormal()).isFalse();
    }

    @Test void returningCarriesValueIncludingNull() {
        assertThat(((Signal.Returning) Signal.returning(null)).value()).isNull();
        assertThat(((Signal.Returning) Signal.returning("x")).value()).isEqualTo("x");
        assertThat(Signal.returning("x").isNormal()).isFalse();
    }
}
