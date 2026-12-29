package org.mvel3.compiler;

import org.junit.jupiter.api.Test;
import org.mvel3.ClassManager;
import org.mvel3.compiler.backend.BytecodeBackend;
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
    void smapIsPresentInCompiledBytecode() {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/javacompat"))
                                                               .build()
                                                               .compile();

        TranspileBackend        backend = new TranspileBackend();
        TranspileBackend.Result result  = backend.compile(frontEnd);
        assertThat(result.hasErrors()).isFalse();

        byte[] calcBytecode = result.bytecode().get("com.example.Calculator");
        assertThat(calcBytecode).isNotNull();

        java.util.concurrent.atomic.AtomicReference<String> debug  = new java.util.concurrent.atomic.AtomicReference<>();
        org.objectweb.asm.ClassReader                       reader = new org.objectweb.asm.ClassReader(calcBytecode);
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public void visitSource(String source, String debugInfo) {
                debug.set(debugInfo);
            }
        }, 0);

        assertThat(debug.get()).isNotNull();
        assertThat(debug.get()).startsWith("SMAP\n");
        assertThat(debug.get()).contains("*S MVEL\n");
        assertThat(debug.get()).contains("Calculator.mvel");

        assertThat(result.sourceMaps()).containsKey("com.example.Calculator");
        assertThat(result.sourceMaps().get("com.example.Calculator").mvelFile())
                .endsWith("Calculator.mvel");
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

        assertThat(frontEnd.diagnostics())
                .anyMatch(d -> d.errorCode().equals("PARSE_ERROR")
                        && d.file().contains("Bad.mvel"));

        TranspileBackend backend = new TranspileBackend();
        TranspileBackend.Result result = backend.compile(frontEnd);

        ClassManager cm = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());

        Class<?> goodClass = classes.get("com.example.Good");
        assertThat(goodClass).isNotNull();

        Object good = newInstance(goodClass);
        assertThat(invoke(goodClass, "add", good, 5, 3)).isEqualTo(8);
    }

    @Test
    void compileSimpleProjectAndLinkCompanionClasses() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/javacompat"))
                                                               .build()
                                                               .compile();
        assertThat(frontEnd.hasErrors()).isFalse();

        TranspileBackend        backend = new TranspileBackend();
        TranspileBackend.Result result  = backend.compile(frontEnd);
        assertThat(result.hasErrors())
                .as("diagnostics: " + result.diagnostics())
                .isFalse();
        assertThat(result.companionFqns()).isEmpty();

        ClassManager          cm      = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(result.bytecode());

        Class<?> calcClass = classes.get("com.example.Calculator");
        assertThat(calcClass).isNotNull();

        org.mvel3.trait.MetaModel metaModel = new org.mvel3.trait.MetaModel();
        metaModel.register(new org.mvel3.trait.TypeDescriptor(
                "com.example.Calculator", null, Map.of(), java.util.List.of()));
        assertThat(metaModel.getType("com.example.Calculator").javaType()).isNull();

        metaModel.linkCompanionClasses(
                java.util.Set.of("com.example.Calculator"), classes);

        org.mvel3.trait.TypeDescriptor linked = metaModel.getType("com.example.Calculator");
        assertThat(linked.javaType()).isNotNull();
        assertThat(linked.javaType()).isEqualTo(calcClass);
        assertThat(linked.javaType().getName()).isEqualTo("com.example.Calculator");
    }


    @Test
    void typeErrorInOneFileDoesNotBlockIndependentFile() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/error-type"))
                                                               .build()
                                                               .compile();

        TranspileBackend        backend = new TranspileBackend();
        TranspileBackend.Result result  = backend.compile(frontEnd);

        assertThat(result.diagnostics())
                .anyMatch(d -> d.severity() == MvelDiagnostic.Severity.ERROR);

        assertThat(result.bytecode()).containsKey("com.example.ValidService");

        ClassManager          cm         = new ClassManager();
        Map<String, Class<?>> classes    = cm.defineNamedClasses(result.bytecode());
        Class<?>              validClass = classes.get("com.example.ValidService");
        assertThat(validClass).isNotNull();

        Object valid = newInstance(validClass);
        assertThat(invoke(validClass, "add", valid, 3, 7)).isEqualTo(10);
    }

    @Test
    void bytecodeBackendIsolatesParseErrors() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/error"))
                                                               .build()
                                                               .compile();

        BytecodeBackend        backend = new BytecodeBackend();
        BytecodeBackend.Result result  = backend.compile(frontEnd);

        assertThat(result.bytecode()).containsKey("com.example.Good");
        assertThat(result.diagnostics())
                .anyMatch(d -> d.file().contains("Bad.mvel"));
    }

    @Test
    void bytecodeBackendIsolatesTypeErrors() throws Exception {
        ProjectCompilationResult frontEnd = MvelProjectCompiler.builder()
                                                               .sourceRoot(Path.of("src/test/resources/projects/error-type"))
                                                               .build()
                                                               .compile();

        BytecodeBackend        backend = new BytecodeBackend();
        BytecodeBackend.Result result  = backend.compile(frontEnd);

        assertThat(result.bytecode()).containsKey("com.example.ValidService");

        ClassManager          cm         = new ClassManager();
        Map<String, Class<?>> classes    = cm.defineNamedClasses(result.bytecode());
        Class<?>              validClass = classes.get("com.example.ValidService");
        assertThat(validClass).isNotNull();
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
