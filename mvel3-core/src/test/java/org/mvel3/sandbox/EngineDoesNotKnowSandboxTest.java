package org.mvel3.sandbox;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Who does not use the sandbox pays nothing for it: no class of the engine refers to one of the sandbox. */
class EngineDoesNotKnowSandboxTest {

    private static final String SANDBOX = "org/mvel3/sandbox/";

    @Test
    void noClassOfTheEngineRefersToTheSandbox() throws Exception {
        Path root = root(SandboxPolicy.class);
        List<Path> engine;
        try (Stream<Path> files = Files.walk(root)) {
            engine = files.filter(f -> f.toString().endsWith(".class"))
                          .filter(f -> !root.relativize(f).toString().replace('\\', '/').startsWith(SANDBOX))
                          .toList();
        }

        assertThat(engine).hasSizeGreaterThan(300);
        assertThat(engine).noneMatch(EngineDoesNotKnowSandboxTest::refersToSandbox);
    }

    @Test
    void theCheckFindsAReference() throws Exception {
        Path test = root(EngineDoesNotKnowSandboxTest.class).resolve(EngineDoesNotKnowSandboxTest.class.getName().replace('.', '/') + ".class");

        assertThat(refersToSandbox(test)).isTrue();
    }

    private static Path root(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    /** Looks at all texts in the constant pool, where names of classes, descriptors and reflective names are. */
    private static boolean refersToSandbox(Path file) {
        try {
            byte[]      bytes  = Files.readAllBytes(file);
            ClassReader reader = new ClassReader(bytes);
            for (int i = 1; i < reader.getItemCount(); i++) {
                int start = reader.getItem(i);
                if (start == 0 || bytes[start - 1] != 1) {continue;}
                String text = new String(bytes, start + 2, reader.readUnsignedShort(start), StandardCharsets.UTF_8);
                if (text.contains(SANDBOX) || text.contains(SANDBOX.replace('/', '.'))) {return true;}
            }
            return false;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
