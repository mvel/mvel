package org.mvel3.tck;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.MVEL;
import org.mvel3.imperfect.CertaintyFactor;
import org.mvel3.shadow.Imperfect;
import org.mvel3.shadow.Shadow;
import org.mvel3.shadow.ShadowRegistry;
import org.mvel3.shadow.ShadowSchema;
import org.mvel3.shadow.Shadowed;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ShadowCompanionTest {

    private static final Set<String> CF_IMPORTS = Set.of(
            "org.mvel3.imperfect.CertaintyFactor");
    private static final Set<String> CF_STATIC_IMPORTS = Set.of(
            "org.mvel3.imperfect.CertaintyFactor.certainty");

    @Imperfect(dimensions = {CertaintyFactor.class})
    public static class Diagnosis implements Shadowed {
        private final String name;
        private final int severity;
        private final Shadow shadow;

        public Diagnosis(String name, int severity) {
            this.name = name;
            this.severity = severity;
            this.shadow = Shadow.create(ShadowSchema.fromClass(Diagnosis.class));
        }

        public String getName() { return name; }
        public int getSeverity() { return severity; }
        @Override public Shadow shadow() { return shadow; }
    }

    public static class ExternalDiagnosis {
        private final String name;
        public ExternalDiagnosis(String name) { this.name = name; }
        public String getName() { return name; }
    }

    @Test
    void shadowRead_shadowedInterface_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                new CertaintyFactor(0.7));

        CertaintyFactor result = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
                .out(CertaintyFactor.class)
                .expression("name#cf")
                .imports(CF_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowRead_registryPath_compiledMode() {
        ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
                .property("name")
                .dimension("cf", CertaintyFactor.class)
                .build();
        ShadowRegistry registry = new ShadowRegistry();
        registry.register(schema);

        ExternalDiagnosis d = new ExternalDiagnosis("flu");
        Shadow shadow = Shadow.create(schema);
        shadow.set(0, 0, new CertaintyFactor(0.8));
        registry.attach(d, shadow);

        CertaintyFactor result = (CertaintyFactor) MVEL.pojo(ExternalDiagnosis.class)
                .out(CertaintyFactor.class)
                .expression("name#cf")
                .shadowRegistry(registry)
                .imports(CF_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result.cf()).isEqualTo(0.8);
    }

    @Test
    void shadowInBooleanExpression_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                new CertaintyFactor(0.7));

        Boolean result = (Boolean) MVEL.pojo(Diagnosis.class)
                .out(Boolean.class)
                .expression("name#cf > 0.5#certainty")
                .imports(CF_IMPORTS)
                .staticImports(CF_STATIC_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result).isTrue();
    }

    @Test
    void scalarShadowComparisonWithNumeric_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                new CertaintyFactor(0.8));

        Boolean result = (Boolean) MVEL.pojo(Diagnosis.class)
                .out(Boolean.class)
                .expression("name#cf > 0.5")
                .imports(CF_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result).isTrue();
    }

    @Test
    void scalarShadowComparisonUnset_returnsFalse_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        Boolean result = (Boolean) MVEL.pojo(Diagnosis.class)
                .out(Boolean.class)
                .expression("name#cf > 0.5")
                .imports(CF_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result).isFalse();
    }

    @Test
    void shadowUnsetProperty_returnsNull_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        Object result = MVEL.pojo(Diagnosis.class)
                .out(CertaintyFactor.class)
                .expression("name#cf")
                .imports(CF_IMPORTS)
                .compile()
                .eval(d);

        assertThat(result).isNull();
    }

    @Test
    void shadowRead_shadowedInterface_interpretedMode() {
        Diagnosis    d      = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                       new CertaintyFactor(0.7));

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(Diagnosis.class));

        CertaintyFactor result = (CertaintyFactor) MVEL.map(
                                                               org.mvel3.transpiler.context.Declaration.from(types))
                                                       .out(CertaintyFactor.class)
                                                       .expression("diagnosis.name#cf")
                                                       .imports(CF_IMPORTS)
                                                       .compile(org.mvel3.Mode.INTERPRETED)
                                                       .eval(vars);

        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowRead_registryPath_interpretedMode() {
        ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
                                          .property("name")
                                          .dimension("cf", CertaintyFactor.class)
                                          .build();
        ShadowRegistry registry = new ShadowRegistry();
        registry.register(schema);

        ExternalDiagnosis d      = new ExternalDiagnosis("flu");
        Shadow            shadow = Shadow.create(schema);
        shadow.set(0, 0, new CertaintyFactor(0.8));
        registry.attach(d, shadow);

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(ExternalDiagnosis.class));

        CertaintyFactor result = (CertaintyFactor) MVEL.map(
                                                               org.mvel3.transpiler.context.Declaration.from(types))
                                                       .out(CertaintyFactor.class)
                                                       .expression("diagnosis.name#cf")
                                                       .shadowRegistry(registry)
                                                       .imports(CF_IMPORTS)
                                                       .compile(org.mvel3.Mode.INTERPRETED)
                                                       .eval(vars);

        assertThat(result.cf()).isEqualTo(0.8);
    }

    @Test
    void shadowUnsetProperty_returnsNull_interpretedMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(Diagnosis.class));

        Object result = MVEL.map(
                                    org.mvel3.transpiler.context.Declaration.from(types))
                            .out(CertaintyFactor.class)
                            .expression("diagnosis.name#cf")
                            .imports(CF_IMPORTS)
                            .compile(org.mvel3.Mode.INTERPRETED)
                            .eval(vars);

        assertThat(result).isNull();
    }

    @Test
    void shadowWrite_shadowedInterface_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        MVEL.pojo(Diagnosis.class)
            .out(Object.class)
            .expression("name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

        ShadowSchema schema = d.shadow().schema();
        CertaintyFactor result = (CertaintyFactor) d.shadow()
                                                    .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowWrite_registryPath_compiledMode() {
        ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
                                          .property("name")
                                          .dimension("cf", CertaintyFactor.class)
                                          .build();
        ShadowRegistry registry = new ShadowRegistry();
        registry.register(schema);

        ExternalDiagnosis d      = new ExternalDiagnosis("flu");
        Shadow            shadow = Shadow.create(schema);
        registry.attach(d, shadow);

        MVEL.pojo(ExternalDiagnosis.class)
            .out(Object.class)
            .expression("name#cf = 0.7#certainty")
            .shadowRegistry(registry)
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

        CertaintyFactor result = (CertaintyFactor) shadow.get(0, 0);
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowWrite_overwrite_compiledMode() {
        Diagnosis    d      = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                       new CertaintyFactor(0.3));

        MVEL.pojo(Diagnosis.class)
            .out(Object.class)
            .expression("name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

        CertaintyFactor result = (CertaintyFactor) d.shadow()
                                                    .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowWrite_thenRead_sameExpression_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        CertaintyFactor result = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
                                                       .out(CertaintyFactor.class)
                                                       .block("name#cf = 0.7#certainty; name#cf;")
                                                       .imports(CF_IMPORTS)
                                                       .staticImports(CF_STATIC_IMPORTS)
                                                       .compile()
                                                       .eval(d);

        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    void shadowWrite_fieldAccess_compiledMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(Diagnosis.class));

        MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Object.class)
            .expression("diagnosis.name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(vars);

        ShadowSchema schema = d.shadow().schema();
        CertaintyFactor result = (CertaintyFactor) d.shadow()
                                                    .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
        assertThat(result.cf()).isEqualTo(0.7);
    }

// --- Shadow Write Tests (interpreted mode) ---

    @Test
    @Disabled("Interpreter picks certainty(String) or certainty(double) by getMethods() order, which is unspecified; fails on Linux/Windows (mvel/mvel#721)")
    void shadowWrite_shadowedInterface_interpretedMode() {
        Diagnosis d = new Diagnosis("flu", 3);

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(Diagnosis.class));

        MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Object.class)
            .expression("diagnosis.name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

        ShadowSchema schema = d.shadow().schema();
        CertaintyFactor result = (CertaintyFactor) d.shadow()
                                                    .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    @Disabled("Interpreter picks certainty(String) or certainty(double) by getMethods() order, which is unspecified; fails on Linux/Windows (mvel/mvel#721)")
    void shadowWrite_registryPath_interpretedMode() {
        ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
                                          .property("name")
                                          .dimension("cf", CertaintyFactor.class)
                                          .build();
        ShadowRegistry registry = new ShadowRegistry();
        registry.register(schema);

        ExternalDiagnosis d      = new ExternalDiagnosis("flu");
        Shadow            shadow = Shadow.create(schema);
        registry.attach(d, shadow);

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(ExternalDiagnosis.class));

        MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Object.class)
            .expression("diagnosis.name#cf = 0.7#certainty")
            .shadowRegistry(registry)
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

        CertaintyFactor result = (CertaintyFactor) shadow.get(0, 0);
        assertThat(result.cf()).isEqualTo(0.7);
    }

    @Test
    @Disabled("Interpreter picks certainty(String) or certainty(double) by getMethods() order, which is unspecified; fails on Linux/Windows (mvel/mvel#721)")
    void shadowWrite_overwrite_interpretedMode() {
        Diagnosis    d      = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                       new CertaintyFactor(0.3));

        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("diagnosis", d);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "diagnosis", org.mvel3.Type.type(Diagnosis.class));

        MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Object.class)
            .expression("diagnosis.name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

        CertaintyFactor result = (CertaintyFactor) d.shadow()
                                                    .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
        assertThat(result.cf()).isEqualTo(0.7);
    }

// --- Compound Assignment Tests ---

    public static class MutablePatient {
        private String name;
        private int    age;

        public MutablePatient(String name, int age) {
                                                        this.name = name;
                                                        this.age  = age;
                                                    }

        public String getName()                     {return name;}

        public int getAge()                         {return age;}

        public void setAge(int age)                 {this.age = age;}
    }

    @Test
    void compoundAssignment_property_interpretedMode() {
        MutablePatient                p    = new MutablePatient("Alice", 25);
        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("patient", p);

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "patient", org.mvel3.Type.type(MutablePatient.class));

        MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Object.class)
            .expression("patient.age += 5")
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

        assertThat(p.getAge()).isEqualTo(30);
    }

    @Test
    void compoundAssignment_indexed_interpretedMode() {
        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("scores", new java.util.ArrayList<>(java.util.List.of(10, 20, 30)));

        @SuppressWarnings({"unchecked", "rawtypes"})
        java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
                "scores", org.mvel3.Type.type(java.util.List.class));

        Object result = MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
                            .out(Object.class)
                            .expression("scores[1] += 5")
                            .compile(org.mvel3.Mode.INTERPRETED)
                            .eval(vars);

        assertThat(result).isEqualTo(25);
        assertThat(((java.util.List<?>) vars.get("scores")).get(1)).isEqualTo(25);
    }

    @Test
    void compoundAssignment_simpleVar_preserved_interpretedMode() {
        java.util.Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("x", 10);

        Object result = MVEL.map()
                            .out(Object.class)
                            .expression("x += 5")
                            .compile(org.mvel3.Mode.INTERPRETED)
                            .eval(vars);

        assertThat(result).isEqualTo(15);
    }


    // --- Schema version validation (#669) ---


    @Test
    void schemaValidation_matchingSchema_evaluatesSuccessfully() {
        Diagnosis    d      = new Diagnosis("flu", 3);
        ShadowSchema schema = d.shadow().schema();
        d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                       CertaintyFactor.certainty("0.8"));

        CertaintyFactor result = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
                                                       .out(CertaintyFactor.class)
                                                       .expression("name#cf")
                                                       .imports(CF_IMPORTS)
                                                       .staticImports(CF_STATIC_IMPORTS)
                                                       .compile()
                                                       .eval(d);

        assertThat(result).isEqualTo(CertaintyFactor.certainty("0.8"));
    }


    @Test
    void schemaValidation_mismatchedFingerprint_throwsAtInstantiation() {
        Map<String, String> staleFingerprints = Map.of(
                Diagnosis.class.getName(), "name,notes,severity|cf");

        assertThatThrownBy(() ->
                                   ShadowSchema.validateFingerprints(staleFingerprints, null))
                .isInstanceOf(org.mvel3.shadow.SchemaVersionMismatchException.class)
                .hasMessageContaining("compiled with [name,notes,severity|cf]")
                .hasMessageContaining("current schema is [name,severity|cf]");
    }


    @Test
    void schemaValidation_dimensionChanged_throwsDiagnostic() {
        // Fingerprint baked at compile-time had two dimensions; live schema only has one
        Map<String, String> staleFingerprints = Map.of(
                Diagnosis.class.getName(), "name,severity|cf,prob");

        assertThatThrownBy(() ->
                                   ShadowSchema.validateFingerprints(staleFingerprints, null))
                .isInstanceOf(org.mvel3.shadow.SchemaVersionMismatchException.class)
                .hasMessageContaining("compiled with [name,severity|cf,prob]")
                .hasMessageContaining("current schema is [name,severity|cf]");
    }


}
