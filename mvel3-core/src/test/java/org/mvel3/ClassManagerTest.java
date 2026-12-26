package org.mvel3;

import org.junit.jupiter.api.Test;
import org.mvel3.javacompiler.JavaCompilerSettings;
import org.mvel3.javacompiler.KieMemoryCompiler;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ClassManagerTest {

    @Test
    void defineNamedClassesLoadsInterDependentClasses() throws Exception {
        String sourceA = """
            package test;
            public interface Greeting {
                String greet();
            }
            """;
        String sourceB = """
            package test;
            public class HelloGreeting implements Greeting {
                public String greet() { return "hello"; }
            }
            """;

        Map<String, byte[]> bytecode = KieMemoryCompiler.compileNoLoad(
            Map.of("test.Greeting", sourceA, "test.HelloGreeting", sourceB),
            getClass().getClassLoader(), new JavaCompilerSettings());

        ClassManager cm = new ClassManager();
        Map<String, Class<?>> classes = cm.defineNamedClasses(bytecode);

        assertThat(classes).containsKeys("test.Greeting", "test.HelloGreeting");
        Class<?> greetingClass = classes.get("test.Greeting");
        Class<?> helloClass = classes.get("test.HelloGreeting");
        assertThat(greetingClass.isAssignableFrom(helloClass)).isTrue();

        Object instance = helloClass.getConstructor().newInstance();
        Object result = helloClass.getMethod("greet").invoke(instance);
        assertThat(result).isEqualTo("hello");
    }

    @Test
    void defineNamedClassesRegistersInGetClass() throws Exception {
        String source = """
            package test;
            public class Simple {
                public int value() { return 42; }
            }
            """;

        Map<String, byte[]> bytecode = KieMemoryCompiler.compileNoLoad(
            Map.of("test.Simple", source),
            getClass().getClassLoader(), new JavaCompilerSettings());

        ClassManager cm = new ClassManager();
        cm.defineNamedClasses(bytecode);

        assertThat(cm.getClass("test.Simple")).isNotNull();
    }
}
