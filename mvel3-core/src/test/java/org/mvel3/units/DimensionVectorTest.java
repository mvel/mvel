package org.mvel3.units;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DimensionVectorTest {

    @Test
    void of_singleDimension() {
        DimensionVector v = DimensionVector.of(Length.class);
        assertThat(v.exponents()).containsEntry(Length.class, 1);
        assertThat(v.exponents()).hasSize(1);
    }

    @Test
    void dimensionless_isEmpty() {
        assertThat(DimensionVector.DIMENSIONLESS.exponents()).isEmpty();
        assertThat(DimensionVector.DIMENSIONLESS.isDimensionless()).isTrue();
    }

    @Test
    void multiply_addExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector time = DimensionVector.of(Time.class);
        DimensionVector result = length.multiply(time);
        assertThat(result.exponents()).containsEntry(Length.class, 1);
        assertThat(result.exponents()).containsEntry(Time.class, 1);
    }

    @Test
    void divide_subtractExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector time = DimensionVector.of(Time.class);
        DimensionVector velocity = length.divide(time);
        assertThat(velocity.exponents()).containsEntry(Length.class, 1);
        assertThat(velocity.exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void divide_sameDimension_producesDimensionless() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector ratio = length.divide(length);
        assertThat(ratio.isDimensionless()).isTrue();
    }

    @Test
    void power_multipliesExponents() {
        DimensionVector length = DimensionVector.of(Length.class);
        DimensionVector area = length.power(2);
        assertThat(area.exponents()).containsEntry(Length.class, 2);
    }

    @Test
    void power_zeroProducesDimensionless() {
        DimensionVector length = DimensionVector.of(Length.class);
        assertThat(length.power(0).isDimensionless()).isTrue();
    }

    @Test
    void multiply_sameDimension_addsExponents() {
        DimensionVector l1 = DimensionVector.of(Length.class);
        DimensionVector l2 = DimensionVector.of(Length.class);
        DimensionVector area = l1.multiply(l2);
        assertThat(area.exponents()).containsEntry(Length.class, 2);
    }

    @Test
    void equality_sameExponents() {
        DimensionVector v1 = DimensionVector.of(Length.class).divide(DimensionVector.of(Time.class));
        DimensionVector v2 = DimensionVector.of(Length.class).divide(DimensionVector.of(Time.class));
        assertThat(v1).isEqualTo(v2);
    }

    @Test
    void immutability_operationsReturnNewInstances() {
        DimensionVector original = DimensionVector.of(Length.class);
        DimensionVector multiplied = original.multiply(DimensionVector.of(Time.class));
        assertThat(original.exponents()).hasSize(1);
        assertThat(multiplied.exponents()).hasSize(2);
    }

    // --- forDimension tests ---

    @DimensionDef(numerator = {Length.class}, denominator = {Time.class})
    interface TestVelocity extends DerivedDimension {}

    @Test
    void forDimension_baseDimension_returnsSingleEntry() {
        DimensionVector v = DimensionVector.forDimension(Length.class);
        assertThat(v).isEqualTo(DimensionVector.of(Length.class));
    }

    @Test
    void forDimension_derivedVolume_computesFromAnnotation() {
        DimensionVector v = DimensionVector.forDimension(Volume.class);
        assertThat(v.exponents()).containsEntry(Length.class, 3);
        assertThat(v.exponents()).hasSize(1);
    }

    @Test
    void forDimension_velocity_hasTwoEntries() {
        DimensionVector v = DimensionVector.forDimension(TestVelocity.class);
        assertThat(v.exponents()).containsEntry(Length.class, 1);
        assertThat(v.exponents()).containsEntry(Time.class, -1);
    }

    @Test
    void volume_algebraicAndDeclared_areCompatible() {
        DimensionVector algebraic = DimensionVector.of(Length.class).power(3);
        DimensionVector declared = DimensionVector.forDimension(Volume.class);
        assertThat(algebraic).isEqualTo(declared);
    }
}
