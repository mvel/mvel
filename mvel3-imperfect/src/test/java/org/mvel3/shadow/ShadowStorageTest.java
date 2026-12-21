package org.mvel3.shadow;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.imperfect.Probability;
import org.mvel3.util.ScalarTypeInfo;

import static org.assertj.core.api.Assertions.*;

class ShadowStorageTest {

    @ShadowDimension("bm")
    public static class BeliefMass {
        private final double belief;
        public BeliefMass(double belief) { this.belief = belief; }
        public double belief() { return belief; }
    }

    @Imperfect(dimensions = {CertaintyFactor.class})
    public record SingleDimDiag(String name, int severity) {}

    @Imperfect(dimensions = {CertaintyFactor.class, BeliefMass.class})
    public record MultiDimDiag(String name) {}

    // --- SingleDimShadow ---

    @Test
    void singleDimCreatedForOneDimension() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        assertThat(schema.dimensionCount()).isEqualTo(1);
        Shadow shadow = Shadow.create(schema);
        assertThat(shadow).isInstanceOf(SingleDimShadow.class);
    }

    @Test
    void singleDimGetSetScalarDouble() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        assertThat(shadow.isSet(dimIdx, propIdx)).isFalse();

        shadow.setScalarDouble(dimIdx, propIdx, 0.85);
        assertThat(shadow.isSet(dimIdx, propIdx)).isTrue();
        assertThat(shadow.getScalarDouble(dimIdx, propIdx)).isEqualTo(0.85);
    }

    @Test
    void singleDimGetReconstructsWrapper() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        shadow.set(dimIdx, propIdx, new CertaintyFactor(0.7));
        Object result = shadow.get(dimIdx, propIdx);
        assertThat(result).isInstanceOf(CertaintyFactor.class);
        assertThat(((CertaintyFactor) result).cf()).isEqualTo(0.7);
    }

    @Test
    void singleDimGetScalarThrowsOnUnset() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        assertThatThrownBy(() -> shadow.getScalarDouble(dimIdx, propIdx))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has not been set");
    }

    @Test
    void singleDimGetReturnsNullOnUnset() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        assertThat(shadow.get(dimIdx, propIdx)).isNull();
    }

    @Test
    void singleDimOverwriteValueWins() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        shadow.setScalarDouble(dimIdx, propIdx, 0.5);
        shadow.setScalarDouble(dimIdx, propIdx, 0.9);
        assertThat(shadow.getScalarDouble(dimIdx, propIdx)).isEqualTo(0.9);
    }

    // --- MultiDimShadow ---

    @Test
    void multiDimCreatedForMultipleDimensions() {
        ShadowSchema schema = ShadowSchema.fromClass(MultiDimDiag.class);
        assertThat(schema.dimensionCount()).isEqualTo(2);
        Shadow shadow = Shadow.create(schema);
        assertThat(shadow).isInstanceOf(MultiDimShadow.class);
    }

    @Test
    void multiDimMixedScalarAndNonScalar() {
        ShadowSchema schema = ShadowSchema.fromClass(MultiDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int cfIdx = schema.dimensionIndex("cf");
        int bmIdx = schema.dimensionIndex("bm");

        assertThat(schema.isScalar(cfIdx)).isTrue();
        assertThat(schema.isScalar(bmIdx)).isFalse();

        shadow.setScalarDouble(cfIdx, propIdx, 0.9);
        assertThat(shadow.getScalarDouble(cfIdx, propIdx)).isEqualTo(0.9);

        BeliefMass bm = new BeliefMass(0.75);
        shadow.set(bmIdx, propIdx, bm);
        assertThat(shadow.get(bmIdx, propIdx)).isSameAs(bm);
    }

    @Test
    void multiDimIndependentDimensions() {
        ShadowSchema schema = ShadowSchema.fromClass(MultiDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int cfIdx = schema.dimensionIndex("cf");
        int bmIdx = schema.dimensionIndex("bm");

        shadow.setScalarDouble(cfIdx, propIdx, 0.75);
        assertThat(shadow.isSet(bmIdx, propIdx)).isFalse();
        assertThat(shadow.isSet(cfIdx, propIdx)).isTrue();
    }

    // --- ShadowSchema integration ---

    @Test
    void schemaExposesScalarInfo() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        int cfIdx = schema.dimensionIndex("cf");
        assertThat(schema.scalarInfo(cfIdx)).isNotNull();
        assertThat(schema.scalarInfo(cfIdx).lane()).isEqualTo(ScalarTypeInfo.PrimitiveLane.DOUBLE);
    }

    @Test
    void schemaExposesPropertyName() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        assertThat(schema.propertyName(schema.propertyIndex("name"))).isEqualTo("name");
    }

    // --- Backward compatibility ---

    @Test
    void setViaObjectGetViaScalar() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        shadow.set(dimIdx, propIdx, new CertaintyFactor(0.6));
        assertThat(shadow.getScalarDouble(dimIdx, propIdx)).isEqualTo(0.6);
    }

    @Test
    void setViaScalarGetViaObject() {
        ShadowSchema schema = ShadowSchema.fromClass(SingleDimDiag.class);
        Shadow shadow = Shadow.create(schema);
        int propIdx = schema.propertyIndex("name");
        int dimIdx = schema.dimensionIndex("cf");

        shadow.setScalarDouble(dimIdx, propIdx, 0.4);
        Object result = shadow.get(dimIdx, propIdx);
        assertThat(result).isInstanceOf(CertaintyFactor.class);
        assertThat(((CertaintyFactor) result).cf()).isEqualTo(0.4);
    }
}
