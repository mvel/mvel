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
                java.util.List.of(), null, null);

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
