package org.mvel3.compiler;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.ClassManager;
import org.mvel3.Mode;
import org.mvel3.compiler.backend.TranspileBackend;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MvelFileParityTest {

    @ParameterizedTest
    @EnumSource(Mode.class)
    void calculatorAddReturnsCorrectResult(Mode mode) throws Exception {
        Object result = executeMethod(
                Path.of("src/test/resources/projects/javacompat"),
                mode, "com.example.Calculator", "add", 3, 7);
        assertThat(result).isEqualTo(10);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void calculatorMultiplyReturnsCorrectResult(Mode mode) throws Exception {
        Object result = executeMethod(
                Path.of("src/test/resources/projects/javacompat"),
                mode, "com.example.Calculator", "multiply", 4, 5);
        assertThat(result).isEqualTo(20);
    }

    private Object executeMethod(Path projectRoot, Mode mode,
                                 String className, String methodName,
                                 Object... args) throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(projectRoot)
                .mode(mode)
                .build().compile();
        assertThat(frontEnd.hasErrors())
                .as("diagnostics: " + frontEnd.diagnostics())
                .isFalse();

        if (mode == Mode.COMPILED) {
            TranspileBackend backend = new TranspileBackend();
            TranspileBackend.Result result = backend.compile(frontEnd);
            assertThat(result.hasErrors())
                    .as("diagnostics: " + result.diagnostics())
                    .isFalse();

            ClassManager cm = new ClassManager();
            Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());
            Class<?> clazz = classes.get(className);
            assertThat(clazz).isNotNull();

            Object instance = newInstance(clazz);
            return invokeMethod(clazz, methodName, instance, args);
        } else {
            MvelFileInterpreter interp = new MvelFileInterpreter(frontEnd, null);
            return interp.invoke(className, methodName, args);
        }
    }

    private static Object newInstance(Class<?> clazz) throws Exception {
        Constructor<?> ctor = clazz.getDeclaredConstructor();
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static Object invokeMethod(Class<?> clazz, String methodName,
                                       Object target, Object... args) throws Exception {
        Class<?>[] paramTypes = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            paramTypes[i] = args[i].getClass() == Integer.class ? int.class : args[i].getClass();
        }
        Method method = clazz.getDeclaredMethod(methodName, paramTypes);
        method.setAccessible(true);
        return method.invoke(target, args);
    }
}
