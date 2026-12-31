package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mvel3.Mode;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvelFileInterpreterTest {

    private static final Path SANDBOX = Path.of("src/test/resources/projects/sandbox");

    private MvelFileInterpreter interpret(Path projectRoot) {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                .sourceRoot(projectRoot)
                .mode(Mode.INTERPRETED)
                .build().compile();
        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        return new MvelFileInterpreter(result, null);
    }

    @Test
    void loadClassByFqn() throws Exception {
        MvelFileInterpreter interp = interpret(SANDBOX);
        Class<?> clazz = interp.loadClass("com.example.Greeter");
        assertThat(clazz).isNotNull();
        assertThat(clazz.getName()).isEqualTo("com.example.Greeter");
    }

    @Test
    void instantiateAndInvokeGreeting() {
        MvelFileInterpreter interp = interpret(SANDBOX);
        Object result = interp.invoke("com.example.Greeter", "greet", "World");
        assertThat(result).isEqualTo("Hello, World!");
    }

    @Test
    void invokeArithmeticMethod() {
        MvelFileInterpreter interp = interpret(SANDBOX);
        Object result = interp.invoke("com.example.Greeter", "add", 3, 7);
        assertThat(result).isEqualTo(10);
    }

    @Test
    void unknownClassThrowsException() {
        MvelFileInterpreter interp = interpret(SANDBOX);
        assertThatThrownBy(() -> interp.loadClass("com.example.NoSuchClass"))
                .isInstanceOf(ClassNotFoundException.class);
    }


    private static final Path CROSSFILE = Path.of("src/test/resources/projects/crossfile");

    @Test
    void crossFileMethodDispatch() {
        MvelFileInterpreter interp    = interpret(CROSSFILE);
        Object              warehouse = interp.instantiate("com.example.Warehouse", "Denver");
        Object              report    = interp.invokeOn(warehouse, "generateReport");
        assertThat(report).isNotNull();
        Object summary = invokeOn(report, "summary");
        assertThat(summary).isEqualTo("Denver: 42 items");
    }

    @Test
    void crossFileCircularReferences() throws Exception {
        MvelFileInterpreter interp = interpret(
                Path.of("src/test/resources/projects/circular"));
        Object serviceA = interp.instantiate("com.example.ServiceA");
        Object serviceB = interp.instantiate("com.example.ServiceB");
        assertThat(interp.invokeOn(serviceA, "getName")).isEqualTo("ServiceA");
        assertThat(interp.invokeOn(serviceB, "getLabel")).isEqualTo("ServiceB");
        assertThat(serviceA.getClass().getField("partner").getType()).isSameAs(serviceB.getClass());
        assertThat(serviceB.getClass().getField("partner").getType()).isSameAs(serviceA.getClass());
    }

    /** The files come in no particular order, so every order has to give the same classes. */
    @Test
    void theOrderOfTheFilesDoesNotMatter(@TempDir Path project) throws Exception {
        write(project, "Alarm", "class Alarm extends Sensor { Reading last() { return new Reading(level() * 2, this); } }");
        write(project, "Reading", "record Reading(int value, Sensor sensor) { String text() { return sensor.name() + \"=\" + value; } }");
        write(project, "Sensor", "class Sensor { com.example.Reading none; int level() { return 21; } String name() { return \"door\"; } }");
        ProjectCompilationResult result = MvelProjectCompiler.builder().sourceRoot(project).mode(Mode.INTERPRETED).build().compile();
        assertThat(result.hasErrors()).as("diagnostics: " + result.diagnostics()).isFalse();
        List<MvelCompilationUnit> units = result.units();
        assertThat(units).hasSize(3);
        for (int[] order : new int[][]{{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}}) {
            MvelFileInterpreter interp = new MvelFileInterpreter(new ProjectCompilationResult(
                    List.of(units.get(order[0]), units.get(order[1]), units.get(order[2])), result.metaModel(),
                    result.typeSolver(), result.diagnostics(), result.mode(), result.classFilter(), result.fileDependencyGraph()), null);
            Object reading = interp.invoke("com.example.Alarm", "last");
            assertThat(reading.getClass().getName()).isEqualTo("com.example.Reading");
            assertThat(interp.invokeOn(reading, "text")).isEqualTo("door=42");
        }
    }

    private static void write(Path project, String name, String type) throws Exception {
        Path directory = Files.createDirectories(project.resolve("com/example"));
        Files.writeString(directory.resolve(name + ".mvel"), "package com.example;\n\n" + type + "\n");
    }

    @Test
    void classFilterBlocksRestrictedMethodCall() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(SANDBOX)
                                                             .mode(Mode.INTERPRETED)
                                                             .build().compile();
        assertThat(result.hasErrors()).isFalse();

        org.mvel3.ClassFilter blockRuntime = clazz ->
                                                     !clazz.getName().equals("java.lang.Runtime");
        MvelFileInterpreter interp = new MvelFileInterpreter(result, blockRuntime);

        assertThatThrownBy(() ->
                                   interp.invoke("com.example.Restricted", "execCommand"))
                .hasMessageContaining("Runtime");
    }

    @Test
    void classFilterAllowsPermittedCalls() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(SANDBOX)
                                                             .mode(Mode.INTERPRETED)
                                                             .build().compile();

        org.mvel3.ClassFilter blockRuntime = clazz ->
                                                     !clazz.getName().equals("java.lang.Runtime");
        MvelFileInterpreter interp = new MvelFileInterpreter(result, blockRuntime);

        Object safe = interp.invoke("com.example.Restricted", "safeOperation");
        assertThat(safe).isEqualTo("safe: 42");
    }

    @Test
    void safePresetBlocksRuntime() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(SANDBOX)
                                                             .mode(Mode.INTERPRETED)
                                                             .build().compile();

        MvelFileInterpreter interp = new MvelFileInterpreter(
                result, org.mvel3.ClassFilter.SAFE_PRESET);

        assertThatThrownBy(() ->
                                   interp.invoke("com.example.Restricted", "execCommand"))
                .hasMessageContaining("not permitted");
    }

    @Test
    void classFilterBlocksAtImportResolution() {
        ProjectCompilationResult result = MvelProjectCompiler.builder()
                                                             .sourceRoot(Path.of("src/test/resources/projects/import-restricted"))
                                                             .mode(Mode.INTERPRETED)
                                                             .build().compile();
        assertThat(result.hasErrors()).isFalse();

        org.mvel3.ClassFilter blockRuntime = clazz ->
                                                     !clazz.getName().equals("java.lang.Runtime");
        assertThatThrownBy(() -> new MvelFileInterpreter(result, blockRuntime))
                .hasMessageContaining("Runtime");
    }


    static Object invokeOn(Object instance, String methodName, Object... args) {
        try {
            for (Method method : instance.getClass().getMethods()) {
                if (method.getName().equals(methodName)
                        && method.getParameterCount() == args.length) {
                    return method.invoke(instance, args);
                }
            }
            throw new NoSuchMethodException(methodName);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
