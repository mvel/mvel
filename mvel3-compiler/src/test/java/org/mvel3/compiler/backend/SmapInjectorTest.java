package org.mvel3.compiler.backend;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.mvel3.javacompiler.JavaCompilerSettings;
import org.mvel3.javacompiler.KieMemoryCompiler;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class SmapInjectorTest {

    @Test
    void injectsSmapIntoBytecode() {
        byte[] bytecode = compileSample();
        String smap = "SMAP\nFoo.java\nMVEL\n*S MVEL\n*F\n1 Foo.mvel\n*L\n1:1\n*E\n";

        SmapInjector injector = new SmapInjector();
        byte[] result = injector.inject(bytecode, smap);

        assertThat(result).isNotNull();
        assertThat(result.length).isGreaterThan(bytecode.length);

        String extracted = extractSourceDebug(result);
        assertThat(extracted).isEqualTo(smap);
    }

    @Test
    void preservesExistingClassStructure() {
        byte[] bytecode = compileSample();
        String smap = "SMAP\nFoo.java\nMVEL\n*S MVEL\n*F\n1 Foo.mvel\n*L\n1:1\n*E\n";

        SmapInjector injector = new SmapInjector();
        byte[] result = injector.inject(bytecode, smap);

        ClassReader reader = new ClassReader(result);
        assertThat(reader.getClassName()).isEqualTo("test/Foo");
    }

    @Test
    void smapEndToEndWithGenerator() {
        byte[] bytecode = compileSample();

        org.mvel3.compiler.SourcePositionMap map = new org.mvel3.compiler.SourcePositionMap(
                "test/Foo.mvel",
                new int[]{0, 1, 2, 3, 4});

        SmapGenerator gen = new SmapGenerator();
        String smap = gen.generate(map, "test.Foo");

        SmapInjector injector = new SmapInjector();
        byte[] result = injector.inject(bytecode, smap);

        String extracted = extractSourceDebug(result);
        assertThat(extracted).startsWith("SMAP\n");
        assertThat(extracted).contains("*S MVEL\n");
        assertThat(extracted).contains("Foo.mvel");
    }

    private byte[] compileSample() {
        String source = """
                package test;
                public class Foo {
                    public int add(int a, int b) { return a + b; }
                }
                """;
        Map<String, byte[]> bytecode = KieMemoryCompiler.compileNoLoad(
                Map.of("test.Foo", source),
                getClass().getClassLoader(),
                new JavaCompilerSettings());
        return bytecode.get("test.Foo");
    }

    private String extractSourceDebug(byte[] bytecode) {
        AtomicReference<String> debug = new AtomicReference<>();
        ClassReader reader = new ClassReader(bytecode);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visitSource(String source, String debugInfo) {
                debug.set(debugInfo);
            }
        }, 0);
        return debug.get();
    }
}
