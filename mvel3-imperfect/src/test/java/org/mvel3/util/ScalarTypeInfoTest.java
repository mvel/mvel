package org.mvel3.util;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.Belief;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.imperfect.Probability;

import static org.assertj.core.api.Assertions.*;

class ScalarTypeInfoTest {

    // --- Detection ---

    @Test
    void certaintyFactorIsScalarDouble() {
        ScalarTypeInfo info = ScalarTypeInfo.of(CertaintyFactor.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.DOUBLE);
        assertThat(info.componentName()).isEqualTo("cf");
    }

    @Test
    void probabilityIsScalarDouble() {
        ScalarTypeInfo info = ScalarTypeInfo.of(Probability.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.DOUBLE);
        assertThat(info.componentName()).isEqualTo("value");
    }

    @Test
    void multiComponentRecordIsNotScalar() {
        assertThat(ScalarTypeInfo.of(Belief.class)).isNull();
    }

    @Test
    void nonRecordClassIsNotScalar() {
        assertThat(ScalarTypeInfo.of(String.class)).isNull();
    }

    @Test
    void intWrapperRecordIsScalarLong() {
        ScalarTypeInfo info = ScalarTypeInfo.of(IntWrapper.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.LONG);
        assertThat(info.componentName()).isEqualTo("value");
    }

    @Test
    void booleanWrapperRecordIsScalarBoolean() {
        ScalarTypeInfo info = ScalarTypeInfo.of(BoolWrapper.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.BOOLEAN);
        assertThat(info.componentName()).isEqualTo("flag");
    }

    @Test
    void floatWrapperWidensToDouble() {
        ScalarTypeInfo info = ScalarTypeInfo.of(FloatWrapper.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.DOUBLE);
    }

    @Test
    void shortWrapperWidensToLong() {
        ScalarTypeInfo info = ScalarTypeInfo.of(ShortWrapper.class);
        assertThat(info).isNotNull();
        assertThat(info.lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.LONG);
    }

    @Test
    void recordWithObjectComponentIsNotScalar() {
        assertThat(ScalarTypeInfo.of(StringWrapper.class)).isNull();
    }

    // --- Extract / Reconstruct ---

    @Test
    void extractDoubleFromCertaintyFactor() {
        ScalarTypeInfo info = ScalarTypeInfo.of(CertaintyFactor.class);
        assertThat(info.extractDouble(new CertaintyFactor(0.85))).isEqualTo(0.85);
    }

    @Test
    void reconstructCertaintyFactor() {
        ScalarTypeInfo info = ScalarTypeInfo.of(CertaintyFactor.class);
        Object result = info.reconstructDouble(0.85);
        assertThat(result).isInstanceOf(CertaintyFactor.class);
        assertThat(((CertaintyFactor) result).cf()).isEqualTo(0.85);
    }

    @Test
    void extractDoubleFromProbability() {
        ScalarTypeInfo info = ScalarTypeInfo.of(Probability.class);
        assertThat(info.extractDouble(Probability.probability(0.6))).isEqualTo(0.6);
    }

    @Test
    void extractLongFromIntWrapper() {
        ScalarTypeInfo info = ScalarTypeInfo.of(IntWrapper.class);
        assertThat(info.extractLong(new IntWrapper(42))).isEqualTo(42L);
    }

    @Test
    void reconstructIntWrapper() {
        ScalarTypeInfo info = ScalarTypeInfo.of(IntWrapper.class);
        Object result = info.reconstructLong(42L);
        assertThat(result).isInstanceOf(IntWrapper.class);
        assertThat(((IntWrapper) result).value()).isEqualTo(42);
    }

    @Test
    void extractBooleanFromBoolWrapper() {
        ScalarTypeInfo info = ScalarTypeInfo.of(BoolWrapper.class);
        assertThat(info.extractBoolean(new BoolWrapper(true))).isTrue();
    }

    @Test
    void reconstructBoolWrapper() {
        ScalarTypeInfo info = ScalarTypeInfo.of(BoolWrapper.class);
        Object result = info.reconstructBoolean(true);
        assertThat(result).isInstanceOf(BoolWrapper.class);
        assertThat(((BoolWrapper) result).flag()).isTrue();
    }

    @Test
    void extractDoubleFromFloatWrapperWidens() {
        ScalarTypeInfo info = ScalarTypeInfo.of(FloatWrapper.class);
        assertThat(info.extractDouble(new FloatWrapper(1.5f))).isEqualTo(1.5);
    }

    @Test
    void reconstructFloatWrapperNarrows() {
        ScalarTypeInfo info = ScalarTypeInfo.of(FloatWrapper.class);
        Object result = info.reconstructDouble(1.5);
        assertThat(result).isInstanceOf(FloatWrapper.class);
        assertThat(((FloatWrapper) result).value()).isEqualTo(1.5f);
    }

    // --- Caching ---

    @Test
    void sameInstanceReturnedOnRepeatCalls() {
        ScalarTypeInfo first = ScalarTypeInfo.of(CertaintyFactor.class);
        ScalarTypeInfo second = ScalarTypeInfo.of(CertaintyFactor.class);
        assertThat(first).isSameAs(second);
    }

    // --- Test helper records ---

    record IntWrapper(int value) {}
    record FloatWrapper(float value) {}
    record ShortWrapper(short value) {}
    record BoolWrapper(boolean flag) {}
    record StringWrapper(String name) {}
}
