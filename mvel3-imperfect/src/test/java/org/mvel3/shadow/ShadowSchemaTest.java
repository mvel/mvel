package org.mvel3.shadow;

import org.junit.jupiter.api.Test;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.imperfect.EpistemicState;
import org.mvel3.imperfect.Probability;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShadowSchemaTest {

    @Imperfect(dimensions = {CertaintyFactor.class})
    public record MedicalDiagnosis(String name, int severity) {}

    @Imperfect(dimensions = {CertaintyFactor.class, Probability.class})
    public static class PatientRecord {
        private String name;
        private int age;
        public String getName() { return name; }
        public int getAge() { return age; }
        public PatientRecord(String name, int age) { this.name = name; this.age = age; }
    }

    @Test
    void fromClass_record_usesDeclarationOrder() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThat(schema.pojoClass()).isEqualTo(MedicalDiagnosis.class);
        assertThat(schema.propertyCount()).isEqualTo(2);
        assertThat(schema.propertyIndex("name")).isEqualTo(0);
        assertThat(schema.propertyIndex("severity")).isEqualTo(1);
        assertThat(schema.dimensionCount()).isEqualTo(1);
        assertThat(schema.dimensionIndex("cf")).isEqualTo(0);
        assertThat(schema.dimensionType(0)).isEqualTo(CertaintyFactor.class);
    }

    @Test
    void fromClass_pojo_usesAlphabeticalOrder() {
        ShadowSchema schema = ShadowSchema.fromClass(PatientRecord.class);
        assertThat(schema.propertyIndex("age")).isEqualTo(0);
        assertThat(schema.propertyIndex("name")).isEqualTo(1);
        assertThat(schema.dimensionCount()).isEqualTo(2);
        assertThat(schema.hasDimension("cf")).isTrue();
        assertThat(schema.hasDimension("prob")).isTrue();
        assertThat(schema.dimensionIndex("cf")).isEqualTo(0);
        assertThat(schema.dimensionIndex("prob")).isEqualTo(1);
    }

    @Test
    void fromClass_noAnnotation_throws() {
        assertThatThrownBy(() -> ShadowSchema.fromClass(String.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not carry @Imperfect");
    }

    @Test
    void propertyIndex_unknownName_throwsWithValidList() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThatThrownBy(() -> schema.propertyIndex("unknown"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name")
                .hasMessageContaining("severity");
    }

    @Test
    void dimensionIndex_unknownTag_throwsWithValidList() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThatThrownBy(() -> schema.dimensionIndex("prob"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cf");
    }

    @Test
    void hasProperty_andHasDimension() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThat(schema.hasProperty("name")).isTrue();
        assertThat(schema.hasProperty("nonexistent")).isFalse();
        assertThat(schema.hasDimension("cf")).isTrue();
        assertThat(schema.hasDimension("unknown")).isFalse();
    }

    @Test
    void builder_producesCanonicalOrder() {
        ShadowSchema schema = ShadowSchema.builder(PatientRecord.class)
                .property("name").property("age")
                .dimension("cf", CertaintyFactor.class)
                .build();
        assertThat(schema.propertyIndex("age")).isEqualTo(0);
        assertThat(schema.propertyIndex("name")).isEqualTo(1);
    }

    @Test
    void builder_invalidProperty_throws() {
        assertThatThrownBy(() ->
                ShadowSchema.builder(PatientRecord.class)
                        .property("nonexistent")
                        .dimension("cf", CertaintyFactor.class)
                        .build()
        ).isInstanceOf(IllegalArgumentException.class)
         .hasMessageContaining("nonexistent");
    }

    @Test
    void builder_duplicateDimensionTag_throws() {
        assertThatThrownBy(() ->
                ShadowSchema.builder(PatientRecord.class)
                        .property("name")
                        .dimension("cf", CertaintyFactor.class)
                        .dimension("cf", Probability.class)
                        .build()
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void builder_noExplicitProperties_discoversAll() {
        ShadowSchema schema = ShadowSchema.builder(PatientRecord.class)
                .dimension("cf", CertaintyFactor.class)
                .build();
        assertThat(schema.propertyCount()).isEqualTo(2);
        assertThat(schema.hasProperty("age")).isTrue();
        assertThat(schema.hasProperty("name")).isTrue();
    }

    @Test
    void shadow_getSet_roundTrips() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        Shadow shadow = Shadow.create(schema);
        CertaintyFactor cf = new CertaintyFactor(0.7);
        shadow.set(0, 0, cf);
        assertThat(shadow.get(0, 0)).isEqualTo(cf);
    }

    @Test
    void shadow_unsetProperty_returnsNull() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        Shadow shadow = Shadow.create(schema);
        assertThat(shadow.get(0, 0)).isNull();
    }

    @Test
    void shadow_multipleDimensions() {
        ShadowSchema schema = ShadowSchema.fromClass(PatientRecord.class);
        Shadow shadow = Shadow.create(schema);
        CertaintyFactor cf = new CertaintyFactor(0.7);
        Probability prob = new Probability(0.9);
        int nameIdx = schema.propertyIndex("name");
        shadow.set(schema.dimensionIndex("cf"), nameIdx, cf);
        shadow.set(schema.dimensionIndex("prob"), nameIdx, prob);
        assertThat(shadow.get(schema.dimensionIndex("cf"), nameIdx)).isEqualTo(cf);
        assertThat(shadow.get(schema.dimensionIndex("prob"), nameIdx)).isEqualTo(prob);
    }

    @Imperfect(dimensions = {CertaintyFactor.class})
    public static class ShadowedDiagnosis implements Shadowed {
        private String name;
        private final Shadow shadow;
        public ShadowedDiagnosis(String name) {
            this.name = name;
            this.shadow = Shadow.create(ShadowSchema.fromClass(ShadowedDiagnosis.class));
        }
        public String getName() { return name; }
        @Override public Shadow shadow() { return shadow; }
    }

    @Test
    void fromClass_shadowedPojo_excludesShadowProperty() {
        ShadowSchema schema = ShadowSchema.fromClass(ShadowedDiagnosis.class);
        assertThat(schema.hasProperty("shadow")).isFalse();
        assertThat(schema.hasProperty("name")).isTrue();
    }

    @ShadowDimension("bm")
    public static class BeliefMass {
        private final double belief;

        public BeliefMass(double belief) {this.belief = belief;}

        public double belief()           {return belief;}
    }

    @Imperfect(dimensions = {BeliefMass.class})
    public record EvidenceItem(String source, double weight) {}

    @Test
    void fromClass_customDimension_resolvesShadowDimensionTag() {
        ShadowSchema schema = ShadowSchema.fromClass(EvidenceItem.class);
        assertThat(schema.hasDimension("bm")).isTrue();
        assertThat(schema.dimensionIndex("bm")).isEqualTo(0);
        assertThat(schema.dimensionType(0)).isEqualTo(BeliefMass.class);
    }

    @Test
    void fromClass_customDimension_missingAnnotation_throws() {
        @Imperfect(dimensions = {String.class})
        class BadDimension {}

        assertThatThrownBy(() -> ShadowSchema.fromClass(BadDimension.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("@ShadowDimension");
    }

    @Test
    void fromClass_customAndBuiltinDimensions() {
        @Imperfect(dimensions = {CertaintyFactor.class, BeliefMass.class})
        class MultiDim {
            public String getName() {return "test";}
        }

        ShadowSchema schema = ShadowSchema.fromClass(MultiDim.class);
        assertThat(schema.dimensionCount()).isEqualTo(2);
        assertThat(schema.hasDimension("bm")).isTrue();
        assertThat(schema.hasDimension("cf")).isTrue();
    }

    @Test
    void fromClass_returnsCachedInstance() {
        ShadowSchema first  = ShadowSchema.fromClass(MedicalDiagnosis.class);
        ShadowSchema second = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThat(second).isSameAs(first);
    }

    // --- EpistemicState shadow integration (#657) ---

    @Imperfect(dimensions = {EpistemicState.class})
    public record TriagePatient(String name, String diagnosis) {}

    @Test
    void epistemicState_shadowDimension_resolves() {
        ShadowSchema schema = ShadowSchema.fromClass(TriagePatient.class);
        assertThat(schema.hasDimension("ep")).isTrue();
        assertThat(schema.dimensionType(schema.dimensionIndex("ep")))
            .isEqualTo(EpistemicState.class);
    }

    @Test
    void epistemicState_shadowGetSet() {
        ShadowSchema schema = ShadowSchema.fromClass(TriagePatient.class);
        Shadow shadow = Shadow.create(schema);

        EpistemicState ep = EpistemicState.known(0.7);
        int nameIdx = schema.propertyIndex("name");
        int epIdx = schema.dimensionIndex("ep");

        shadow.set(epIdx, nameIdx, ep);
        assertThat(shadow.get(epIdx, nameIdx)).isEqualTo(ep);
        assertThat(((EpistemicState) shadow.get(epIdx, nameIdx)).known()).isEqualTo(0.7);
    }

    @Test
    void epistemicState_withBuiltinDimension() {
        @Imperfect(dimensions = {CertaintyFactor.class, EpistemicState.class})
        class MultiDimPatient {
            public String getName() { return "test"; }
        }

        ShadowSchema schema = ShadowSchema.fromClass(MultiDimPatient.class);
        assertThat(schema.dimensionCount()).isEqualTo(2);
        assertThat(schema.hasDimension("cf")).isTrue();
        assertThat(schema.hasDimension("ep")).isTrue();
    }


    // --- Schema fingerprint and validation (#669) ---

    public static class UnannotatedPojo {
        private String name;

        public String getName() {return name;}
    }

    @Test
    void fingerprint_producesCanonicalString() {
        ShadowSchema schema = ShadowSchema.fromClass(PatientRecord.class);
        assertThat(schema.fingerprint()).isEqualTo("age,name|cf,prob");
    }

    @Test
    void fingerprint_singleDimension() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        assertThat(schema.fingerprint()).isEqualTo("name,severity|cf");
    }

    @Test
    void fingerprint_stableAcrossCalls() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        String       first  = schema.fingerprint();
        String       second = schema.fingerprint();
        assertThat(first).isEqualTo(second);
    }

    @Test
    void validateFingerprints_matchingSchema_noException() {
        ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
        Map<String, String> expected = Map.of(
                MedicalDiagnosis.class.getName(), schema.fingerprint());
        ShadowSchema.validateFingerprints(expected, null);
    }

    @Test
    void validateFingerprints_mismatchedSchema_throwsWithDiagnostic() {
        String wrongFingerprint = "name,severity,notes|cf";
        Map<String, String> expected = Map.of(
                MedicalDiagnosis.class.getName(), wrongFingerprint);
        assertThatThrownBy(() -> ShadowSchema.validateFingerprints(expected, null))
                .isInstanceOf(SchemaVersionMismatchException.class)
                .hasMessageContaining("compiled with [name,severity,notes|cf]")
                .hasMessageContaining("current schema is [name,severity|cf]");
    }

    @Test
    void validateFingerprints_classNotFound_throwsWithMessage() {
        Map<String, String> expected = Map.of(
                "com.nonexistent.Gone", "a,b|cf");
        assertThatThrownBy(() -> ShadowSchema.validateFingerprints(expected, null))
                .isInstanceOf(SchemaVersionMismatchException.class)
                .hasMessageContaining("class not found")
                .hasMessageContaining("com.nonexistent.Gone");
    }

    @Test
    void validateFingerprints_withRegistry_usesRegistrySchema() {
        ShadowRegistry registry = new ShadowRegistry();
        ShadowSchema schema = ShadowSchema.builder(UnannotatedPojo.class)
                                          .property("name")
                                          .dimension("cf", CertaintyFactor.class)
                                          .build();
        registry.register(schema);

        Map<String, String> expected = Map.of(
                UnannotatedPojo.class.getName(), schema.fingerprint());
        ShadowSchema.validateFingerprints(expected, registry);
    }

}
