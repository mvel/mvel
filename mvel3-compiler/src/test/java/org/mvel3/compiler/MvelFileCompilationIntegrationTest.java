package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.ClassManager;
import org.mvel3.compiler.backend.TranspileBackend;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MvelFileCompilationIntegrationTest {

    @Test
    void compileMvelFileAndExecute() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/javacompat"))
                .build()
                .compile();
        assertThat(frontEnd.hasErrors()).isFalse();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);
        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();

        ClassManager cm = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());

        Class<?> calcClass = classes.get("com.example.Calculator");
        assertThat(calcClass).isNotNull();

        Object calculator = newInstance(calcClass);
        assertThat(invoke(calcClass, "add", calculator, 3, 7)).isEqualTo(10);
        assertThat(invoke(calcClass, "multiply", calculator, 4, 5)).isEqualTo(20);
    }

    @Test
    void compileCircularReferencesAndLoad() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/circular"))
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);
        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();

        ClassManager cm = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());

        Class<?> serviceA = classes.get("com.example.ServiceA");
        Class<?> serviceB = classes.get("com.example.ServiceB");
        assertThat(serviceA).isNotNull();
        assertThat(serviceB).isNotNull();

        Object a = newInstance(serviceA);
        assertThat(invoke(serviceA, "getName", a)).isEqualTo("ServiceA");

        Object b = newInstance(serviceB);
        assertThat(invoke(serviceB, "getLabel", b)).isEqualTo("ServiceB");
    }

    @Test
    void compileMultipleFilesFromErrorProject() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                .sourceRoot(Path.of("src/test/resources/projects/error"))
                .build()
                .compile();

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);

        ClassManager cm = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());

        Class<?> goodClass = classes.get("com.example.Good");
        assertThat(goodClass).isNotNull();

        Object good = newInstance(goodClass);
        assertThat(invoke(goodClass, "add", good, 5, 3)).isEqualTo(8);
    }

    private static Object newInstance(Class<?> clazz) throws Exception {
        Constructor<?> ctor = clazz.getDeclaredConstructor();
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static Object invoke(Class<?> clazz, String methodName, Object target,
                                 Object... args) throws Exception {
        Class<?>[] paramTypes = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            paramTypes[i] = args[i].getClass() == Integer.class ? int.class : args[i].getClass();
        }
        Method method = clazz.getDeclaredMethod(methodName, paramTypes);
        method.setAccessible(true);
        return method.invoke(target, args);
    }
}
