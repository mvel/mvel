package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.Mode;

import java.lang.reflect.Method;
import java.nio.file.Path;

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

    @org.junit.jupiter.api.Disabled("Circular references need batch class loading — follow-up issue")
    @Test
    void crossFileCircularReferences() {
        MvelFileInterpreter interp = interpret(
                Path.of("src/test/resources/projects/circular"));
        assertThat(interp.getLoadedClasses()).containsKey("com.example.ServiceA");
        assertThat(interp.getLoadedClasses()).containsKey("com.example.ServiceB");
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
