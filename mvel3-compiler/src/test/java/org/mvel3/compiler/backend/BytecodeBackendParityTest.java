package org.mvel3.compiler.backend;

import org.junit.jupiter.api.Test;
import org.mvel3.compiler.MvelProjectCompiler;
import org.mvel3.compiler.ProjectCompilationResult;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BytecodeBackendParityTest {

    @Test
    void mixedConstructProjectProducesSameBehaviorAcrossBackends() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-mixed");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors: " + javacResult.diagnostics()).isFalse();
        assertThat(bytecodeResult.hasErrors()).as("bytecode errors: " + bytecodeResult.diagnostics()).isFalse();

        assertThat(bytecodeResult.bytecode().keySet())
                .as("bytecode backend should produce the same classes as javac")
                .containsAll(javacResult.bytecode().keySet());

        verifyBehavior(javacResult.bytecode(), "javac");
        verifyBehavior(bytecodeResult.bytecode(), "bytecode");
    }

    @Test
    void mixedConstructProjectCompilesAllUnitsDirectly() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-mixed");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.stats().direct())
                .as("all 4 units should compile directly — fallback: " + result.stats().fallback()
                        + " diagnostics: " + result.diagnostics())
                .isEqualTo(4);
        assertThat(result.stats().fallback()).isEqualTo(0);
    }

    @Test
    void crossFileITProjectProducesSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("../mvel3-maven-plugin/src/test/resources/projects/cross-file");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(bytecodeResult.hasErrors()).as("bytecode errors").isFalse();
        assertThat(bytecodeResult.stats().fallback()).isEqualTo(0);

        verifyCrossFileBehavior(javacResult.bytecode(), "javac");
        verifyCrossFileBehavior(bytecodeResult.bytecode(), "bytecode");
    }

    @Test
    void preferModeFallsBackGracefullyForUnsupportedConstructs() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-unsupported");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.stats().fallback())
                .as("unsupported enum should fall back")
                .isGreaterThanOrEqualTo(1);
        assertThat(result.bytecode()).containsKey("com.example.Status");

        var fallbackDiags = result.diagnostics().stream()
                .filter(d -> d.phase() == org.mvel3.compiler.MvelDiagnostic.Phase.BYTECODE)
                .toList();
        assertThat(fallbackDiags).isNotEmpty();
        assertThat(fallbackDiags.get(0).message())
                .as("fallback diagnostic should explain what's unsupported")
                .contains("enum constants with class bodies");

        Class<?> statusClass = loadClass(result.bytecode(), "com.example.Status");
        assertThat(statusClass.isEnum()).isTrue();
    }

    @Test
    void requireModeFailsWithActionableErrorForUnsupportedConstructs() throws Exception {
        ProjectCompilationResult frontEnd = compile("bytecode-unsupported");
        BytecodeBackend.Result result = new BytecodeBackend().compile(frontEnd);

        assertThat(result.stats().fallback())
                .as("require mode should detect fallback units")
                .isGreaterThanOrEqualTo(1);

        var fallbackDiags = result.diagnostics().stream()
                .filter(d -> d.phase() == org.mvel3.compiler.MvelDiagnostic.Phase.BYTECODE)
                .toList();
        assertThat(fallbackDiags).isNotEmpty();
        assertThat(fallbackDiags.get(0).file()).contains("Status.mvel");
        assertThat(fallbackDiags.get(0).message()).contains("enum constants with class bodies");
    }

    private void verifyBehavior(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> priorityClass = loader.loadClass("com.example.clinic.Priority");
        Class<?> patientClass = loader.loadClass("com.example.clinic.Patient");
        Class<?> wardClass = loader.loadClass("com.example.clinic.Ward");
        Class<?> treatableClass = loader.loadClass("com.example.clinic.Treatable");

        assertThat(priorityClass.isEnum()).as(backend + ": Priority is enum").isTrue();
        assertThat(treatableClass.isInterface()).as(backend + ": Treatable is interface").isTrue();
        assertThat(treatableClass.isAssignableFrom(patientClass))
                .as(backend + ": Patient implements Treatable").isTrue();

        Object critical = priorityClass.getDeclaredMethod("valueOf", String.class).invoke(null, "CRITICAL");
        Object routine = priorityClass.getDeclaredMethod("valueOf", String.class).invoke(null, "ROUTINE");

        Object p1 = patientClass.getDeclaredConstructor(String.class, String.class, priorityClass)
                .newInstance("Ada", "fracture", critical);
        Object p2 = patientClass.getDeclaredConstructor(String.class, String.class, priorityClass)
                .newInstance("Bob", "headache", routine);

        Method triageLabel = patientClass.getDeclaredMethod("triageLabel");
        assertThat(triageLabel.invoke(p1)).as(backend + ": triageLabel p1")
                .isEqualTo("[CRITICAL] Ada — fracture");
        assertThat(triageLabel.invoke(p2)).as(backend + ": triageLabel p2")
                .isEqualTo("[ROUTINE] Bob — headache");

        Method condition = patientClass.getDeclaredMethod("condition");
        assertThat(condition.invoke(p1)).as(backend + ": condition").isEqualTo("fracture");

        Method severity = patientClass.getDeclaredMethod("severity");
        assertThat(severity.invoke(p1)).as(backend + ": severity CRITICAL").isEqualTo(0);
        assertThat(severity.invoke(p2)).as(backend + ": severity ROUTINE").isEqualTo(2);

        Object ward = wardClass.getDeclaredConstructor(String.class).newInstance("Emergency");
        Object patients = Array.newInstance(patientClass, 2);
        Array.set(patients, 0, p1);
        Array.set(patients, 1, p2);

        Method countCritical = wardClass.getDeclaredMethod("countCritical", patients.getClass());
        assertThat(countCritical.invoke(ward, patients)).as(backend + ": countCritical").isEqualTo(1);

        Method summary = wardClass.getDeclaredMethod("summary", patients.getClass());
        assertThat(summary.invoke(ward, patients)).as(backend + ": summary")
                .isEqualTo("Emergency: 2 patients, 1 critical");
    }

    private void verifyCrossFileBehavior(Map<String, byte[]> bytecode, String backend) throws Exception {
        MapClassLoader loader = new MapClassLoader(bytecode, getClass().getClassLoader());

        Class<?> productClass = loader.loadClass("com.example.warehouse.Product");
        Class<?> inventoryClass = loader.loadClass("com.example.warehouse.Inventory");

        Object p1 = productClass.getDeclaredConstructor(String.class, double.class)
                .newInstance("Widget", 9.99);
        Object p2 = productClass.getDeclaredConstructor(String.class, double.class)
                .newInstance("Gadget", 29.99);

        Method label = productClass.getDeclaredMethod("label");
        assertThat(label.invoke(p1)).as(backend + ": label").isEqualTo("Widget ($9.99)");

        Object inventory = inventoryClass.getDeclaredConstructor().newInstance();
        Object products = Array.newInstance(productClass, 2);
        Array.set(products, 0, p1);
        Array.set(products, 1, p2);

        Method countExpensive = inventoryClass.getDeclaredMethod("countExpensive", products.getClass(), double.class);
        assertThat(countExpensive.invoke(inventory, products, 15.0))
                .as(backend + ": countExpensive").isEqualTo(1);
    }

    @Test
    void mvelSugarProjectCompilesDirectlyWithSameBehavior() throws Exception {
        ProjectCompilationResult frontEnd = compile("../mvel3-maven-plugin/src/test/resources/projects/mvel-sugar");

        TranspileBackend.Result javacResult = new TranspileBackend().compile(frontEnd);
        BytecodeBackend.Result bytecodeResult = new BytecodeBackend().compile(frontEnd);

        assertThat(javacResult.hasErrors()).as("javac errors").isFalse();
        assertThat(bytecodeResult.hasErrors())
                .as("bytecode errors: " + bytecodeResult.diagnostics())
                .isFalse();
        assertThat(bytecodeResult.stats().fallback())
                .as("mvel-sugar should compile directly — diagnostics: " + bytecodeResult.diagnostics())
                .isEqualTo(0);

        verifyMvelSugar(javacResult.bytecode(), "javac");
        verifyMvelSugar(bytecodeResult.bytecode(), "bytecode");
    }

    private void verifyMvelSugar(Map<String, byte[]> bytecode, String backend) throws Exception {
        Class<?> helper = loadClass(bytecode, "com.example.recipe.RecipeHelper");
        Object instance = helper.getDeclaredConstructor().newInstance();

        Method totalCalories = helper.getDeclaredMethod("totalCalories", int.class, int.class, int.class);
        assertThat(totalCalories.invoke(instance, 30, 50, 20))
                .as(backend + ": totalCalories").isEqualTo(500);

        Method classify = helper.getDeclaredMethod("classify", int.class);
        assertThat(classify.invoke(instance, 150)).as(backend + ": classify light").isEqualTo("light");
        assertThat(classify.invoke(instance, 350)).as(backend + ": classify moderate").isEqualTo("moderate");
        assertThat(classify.invoke(instance, 600)).as(backend + ": classify heavy").isEqualTo("heavy");

        Method describeServing = helper.getDeclaredMethod("describeServing", String.class, Integer.class);
        assertThat(describeServing.invoke(instance, "Pasta", 4))
                .as(backend + ": describeServing").isEqualTo("Pasta serves 4");
        assertThat(describeServing.invoke(instance, null, null))
                .as(backend + ": describeServing nulls").isEqualTo("unknown dish serves 1");

        Method firstIngredient = helper.getDeclaredMethod("firstIngredient", java.util.List.class);
        assertThat(firstIngredient.invoke(instance, java.util.List.of("flour", "sugar")))
                .as(backend + ": firstIngredient").isEqualTo("flour");
        assertThat(firstIngredient.invoke(instance, (Object) null))
                .as(backend + ": firstIngredient null").isEqualTo("none");
    }

    private Class<?> loadClass(Map<String, byte[]> bytecode, String name) throws Exception {
        return new MapClassLoader(bytecode, getClass().getClassLoader()).loadClass(name);
    }

    private ProjectCompilationResult compile(String projectPath) {
        return MvelProjectCompiler.builder()
                .sourceRoot(Path.of(projectPath.startsWith("..") ? projectPath : "src/test/resources/projects/" + projectPath))
                .build()
                .compile();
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
