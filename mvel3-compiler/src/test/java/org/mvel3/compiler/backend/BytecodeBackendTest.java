package org.mvel3.compiler.backend;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BytecodeBackendTest {

    @Test
    void aSingleClassWithOneMethodCompilesToLoadableBytecode() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-simple");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Patient");

        Class<?> patientClass = loadClass(result.bytecode(), "com.example.Patient");
        Object patient = patientClass.getDeclaredConstructor(String.class, int.class)
                .newInstance("Ada Lovelace", 36);
        Method summary = patientClass.getDeclaredMethod("summary");
        assertThat(summary.invoke(patient)).isEqualTo("Ada Lovelace (age 36)");
    }

    @Test
    void twoClassesWhereOneReferencesTheOtherCompileRegardlessOfDeclarationOrder() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-crossfile");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Hospital");
        assertThat(result.bytecode()).containsKey("com.example.Ward");

        MapClassLoader loader = new MapClassLoader(result.bytecode(), getClass().getClassLoader());
        Class<?> hospitalClass = loader.loadClass("com.example.Hospital");
        Object hospital = hospitalClass.getDeclaredConstructor(String.class)
                .newInstance("St Mary's");
        Method createWard = hospitalClass.getDeclaredMethod("createWard", String.class);
        Object ward = createWard.invoke(hospital, "Emergency");
        Method label = ward.getClass().getDeclaredMethod("label");
        assertThat(label.invoke(ward)).isEqualTo("St Mary's — Emergency");
    }

    @Test
    void emptyProjectWithNoUnitsProducesEmptyResult() {
        ProjectCompilationResult frontEnd = new ProjectCompilationResult(
                java.util.List.of(), new org.mvel3.trait.MetaModel(), null,
                java.util.List.of(), null, null, java.util.Map.of());

        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.bytecode()).isEmpty();
        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    void circularCrossUnitReferencesCompile() throws Exception {
        ProjectCompilationResult frontEnd = compile("circular");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.ServiceA");
        assertThat(result.bytecode()).containsKey("com.example.ServiceB");

        MapClassLoader loader = new MapClassLoader(result.bytecode(), getClass().getClassLoader());
        Class<?> serviceA = loader.loadClass("com.example.ServiceA");
        Method getName = serviceA.getDeclaredMethod("getName");
        getName.setAccessible(true);
        var constructor = serviceA.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object a = constructor.newInstance();
        assertThat(getName.invoke(a)).isEqualTo("ServiceA");
    }

    @Test
    void statsReportCorrectCountsForSingleFile() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-simple");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.stats().direct()).isEqualTo(1);
        assertThat(result.stats().fallback()).isEqualTo(0);
    }

    @Test
    void crossFileUnitsCompileDirectlyWithCorrectStats() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-crossfile");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.stats().direct())
                .as("direct count — fallback: " + result.stats().fallback()
                        + " diagnostics: " + result.diagnostics())
                .isEqualTo(2);
        assertThat(result.stats().fallback()).isEqualTo(0);
    }

    @Test
    void enumCompilesToBytecodeWithValuesAndValueOf() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-enum");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Triage");
        assertThat(result.stats().direct()).isEqualTo(1);

        Class<?> triageClass = loadClass(result.bytecode(), "com.example.Triage");
        assertThat(triageClass.isEnum()).isTrue();
        Object[] values = (Object[]) triageClass.getDeclaredMethod("values").invoke(null);
        assertThat(values).hasSize(3);
        assertThat(values[0].toString()).isEqualTo("RED");
        assertThat(values[1].toString()).isEqualTo("YELLOW");
        assertThat(values[2].toString()).isEqualTo("GREEN");
        Object yellow = triageClass.getDeclaredMethod("valueOf", String.class).invoke(null, "YELLOW");
        assertThat(((Enum<?>) yellow).ordinal()).isEqualTo(1);
    }

    @Test
    void enumWithConstructorArgsCompilesToBytecode() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-enum-args");
        BytecodeBackend.Result   result   = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Coin");
        assertThat(result.stats().direct())
            .as("direct — fallback: " + result.stats().fallback() + " diagnostics: " + result.diagnostics())
            .isEqualTo(1);

        Class<?> coinClass = loadClass(result.bytecode(), "com.example.Coin");
        assertThat(coinClass.isEnum()).isTrue();
        Object[] values = (Object[]) coinClass.getDeclaredMethod("values").invoke(null);
        assertThat(values).hasSize(4);
        assertThat(values[0].toString()).isEqualTo("PENNY");
        Object dime      = coinClass.getDeclaredMethod("valueOf", String.class).invoke(null, "DIME");
        Method toDollars = coinClass.getDeclaredMethod("toDollars", int.class);
        assertThat(toDollars.invoke(dime, 3)).isEqualTo(30);
    }

    @Test
    void enumWithClassBodiesCompilesToBytecodeWithPolymorphicDispatch() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-enum-bodies");
        BytecodeBackend.Result   result   = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Operation");
        assertThat(result.stats().direct())
                .as("direct — fallback: " + result.stats().fallback() + " diagnostics: " + result.diagnostics())
                .isEqualTo(1);

        Class<?> opClass = loadClass(result.bytecode(), "com.example.Operation");
        assertThat(opClass.isEnum()).isTrue();
        Object[] values = (Object[]) opClass.getDeclaredMethod("values").invoke(null);
        assertThat(values).hasSize(3);
        Method apply = opClass.getDeclaredMethod("apply", int.class, int.class);
        Object add   = opClass.getDeclaredMethod("valueOf", String.class).invoke(null, "ADD");
        Object sub   = opClass.getDeclaredMethod("valueOf", String.class).invoke(null, "SUB");
        Object mul   = opClass.getDeclaredMethod("valueOf", String.class).invoke(null, "MUL");
        assertThat(apply.invoke(add, 3, 4)).isEqualTo(7);
        assertThat(apply.invoke(sub, 10, 3)).isEqualTo(7);
        assertThat(apply.invoke(mul, 3, 4)).isEqualTo(12);
    }


    @Test
    void interfaceCompilesToBytecodeWithCorrectFlags() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-interface");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Diagnosable");
        assertThat(result.stats().direct()).isEqualTo(1);

        Class<?> diagnosable = loadClass(result.bytecode(), "com.example.Diagnosable");
        assertThat(diagnosable.isInterface()).isTrue();
        assertThat(diagnosable.getDeclaredMethods()).hasSize(1);
        assertThat(diagnosable.getDeclaredMethods()[0].getName()).isEqualTo("diagnose");
    }

    @Test
    void enumAndClassReferencingItCompileDirectly() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-enum-crossfile");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Severity");
        assertThat(result.bytecode()).containsKey("com.example.Alert");
        assertThat(result.stats().direct()).isEqualTo(2);
        assertThat(result.stats().fallback()).isEqualTo(0);

        MapClassLoader loader = new MapClassLoader(result.bytecode(), getClass().getClassLoader());
        Class<?> severityClass = loader.loadClass("com.example.Severity");
        Class<?> alertClass = loader.loadClass("com.example.Alert");
        Object critical = severityClass.getDeclaredMethod("valueOf", String.class).invoke(null, "CRITICAL");
        Object alert = alertClass.getDeclaredConstructor(String.class, severityClass)
                .newInstance("server down", critical);
        Method format = alertClass.getDeclaredMethod("format");
        assertThat(format.invoke(alert)).isEqualTo("[CRITICAL] server down");
    }


    @Test
    void recordCompilesToBytecodeWithComponentAccessorsAndObjectMethods() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-record");
        BytecodeBackend.Result   result   = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Patient");
        assertThat(result.stats().direct()).isEqualTo(1);

        Class<?> patientClass = loadClass(result.bytecode(), "com.example.Patient");
        assertThat(patientClass.getSuperclass()).isEqualTo(java.lang.Record.class);
        assertThat(patientClass.isRecord()).isTrue();

        Object patient = patientClass.getDeclaredConstructor(String.class, int.class)
                                     .newInstance("Ada Lovelace", 36);

        assertThat(patientClass.getDeclaredMethod("name").invoke(patient)).isEqualTo("Ada Lovelace");
        assertThat(patientClass.getDeclaredMethod("age").invoke(patient)).isEqualTo(36);
        assertThat(patientClass.getDeclaredMethod("summary").invoke(patient)).isEqualTo("Ada Lovelace (age 36)");
        assertThat(patientClass.getDeclaredMethod("toString").invoke(patient)).isEqualTo("Patient[name=Ada Lovelace, age=36]");

        Object same = patientClass.getDeclaredConstructor(String.class, int.class)
                                  .newInstance("Ada Lovelace", 36);
        assertThat(patientClass.getDeclaredMethod("equals", Object.class).invoke(patient, same)).isEqualTo(true);
        assertThat(patientClass.getDeclaredMethod("hashCode").invoke(patient))
                .isEqualTo(patientClass.getDeclaredMethod("hashCode").invoke(same));
    }

    @Test
    void recordAndClassReferencingItCompileDirectly() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-record-crossfile");
        BytecodeBackend.Result   result   = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.bytecode()).containsKey("com.example.Vitals");
        assertThat(result.bytecode()).containsKey("com.example.Patient");
        assertThat(result.stats().direct()).isEqualTo(2);
        assertThat(result.stats().fallback()).isEqualTo(0);

        MapClassLoader loader       = new MapClassLoader(result.bytecode(), getClass().getClassLoader());
        Class<?>       vitalsClass  = loader.loadClass("com.example.Vitals");
        Class<?>       patientClass = loader.loadClass("com.example.Patient");
        Object vitals = vitalsClass.getDeclaredConstructor(int.class, int.class)
                                   .newInstance(72, 120);
        Object patient = patientClass.getDeclaredConstructor(String.class, vitalsClass)
                                     .newInstance("Florence Nightingale", vitals);
        Method status = patientClass.getDeclaredMethod("status");
        assertThat(status.invoke(patient)).isEqualTo("Florence Nightingale: healthy");
    }


    private ProjectCompilationResult compile(String projectName) {
        return MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/" + projectName))
                .build()
                .compile();
    }

    private Class<?> loadClass(Map<String, byte[]> bytecode, String name) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());
        return loader.loadClass(name);
    }

    private static class MapClassLoader extends ClassLoader {
        private final Map<String, byte[]> bytecode;

        MapClassLoader(Map<String, byte[]> bytecode, ClassLoader parent) {
            super(parent);
            this.bytecode = bytecode;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = bytecode.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            throw new ClassNotFoundException(name);
        }
    }
}
