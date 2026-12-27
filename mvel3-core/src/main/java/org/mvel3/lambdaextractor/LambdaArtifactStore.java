package org.mvel3.lambdaextractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Dumb byte-level I/O for persisted lambda classfiles. The {@code persistenceRoot}
 * is used only by {@link #deleteAll()}; {@link #exists(ArtifactRef)} and
 * {@link #readBytes(ArtifactRef)} work directly off the path embedded in the
 * {@link ArtifactRef}.
 */
public final class LambdaArtifactStore {

    private static final int NEWEST_CLASS_FILE = 44 + Runtime.version().feature();

    private final Path persistenceRoot;

    public LambdaArtifactStore(Path persistenceRoot) {
        this.persistenceRoot = persistenceRoot;
    }

    /** True iff the class and those nested in it are on disk, and this JVM is not too old for them. */
    public boolean exists(ArtifactRef ref) {
        if (!Files.exists(ref.classFile())) {
            return false;
        }
        try {
            byte[] bytes = readBytes(ref);
            return bytes.length < 8 // broken, which is for the loader to report
                   || ((bytes[6] & 0xFF) << 8 | bytes[7] & 0xFF) <= NEWEST_CLASS_FILE
                      && nestedClasses(bytes).stream().allMatch(nested -> Files.exists(fileOf(ref, nested)));
        } catch (IOException e) {
            return false;
        }
    }

    public byte[] readBytes(ArtifactRef ref) throws IOException {
        return Files.readAllBytes(ref.classFile());
    }

    /** Reads a class together with those nested in it, such as an anonymous class. The key is the name of the class. */
    static Map<String, byte[]> readAll(ArtifactRef ref) throws IOException {
        Map<String, byte[]> classes = new HashMap<>();
        byte[] bytes = Files.readAllBytes(ref.classFile());
        classes.put(ref.fqn(), bytes);
        for (String nested : nestedClasses(bytes)) {
            Path file = fileOf(ref, nested);
            if (Files.exists(file)) {
                classes.put(nested.replace('/', '.'), Files.readAllBytes(file));
            }
        }
        return classes;
    }

    /** A class file lists all classes nested in the class, however deep, as they belong to one nest. */
    private static List<String> nestedClasses(byte[] bytes) {
        List<String> nested = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visitNestMember(String name) {
                nested.add(name);
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return nested;
    }

    private static Path fileOf(ArtifactRef ref, String nested) {
        return ref.classFile().resolveSibling(nested.substring(nested.lastIndexOf('/') + 1) + ".class");
    }

    public void deleteAll() throws IOException {
        if (!Files.exists(persistenceRoot)) return;
        try (Stream<Path> walk = Files.walk(persistenceRoot)) {
            walk.sorted((a, b) -> b.getNameCount() - a.getNameCount())
                .forEach(path -> {
                    try { Files.deleteIfExists(path); }
                    catch (IOException ignored) { /* best-effort */ }
                });
        }
    }
}
