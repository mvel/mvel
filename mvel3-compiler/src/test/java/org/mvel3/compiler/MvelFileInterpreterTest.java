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
