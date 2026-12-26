package org.mvel3;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * This defines the classes. It ensures only one class exists for an equal set of blocks.
 */
public class ClassManager {
    private static final boolean STATIC_LAMBDAS_WORK_IN_HIDDEN_CLASS = Runtime.version().feature() >= 25;

    private Map<String, Class<?>> classes;

    private Map<ClassEntry, Class<?>> entries;

    private Supplier<MethodHandles.Lookup> lookupSupplier;

    public ClassManager() {
        this(() -> MethodHandles.lookup());
    }

    public ClassManager(Supplier<MethodHandles.Lookup> lookupSupplier) {
        this.lookupSupplier = lookupSupplier;
        this.classes = new HashMap<>();
        this.entries = new HashMap<>();
    }

    public <T> Class<T> getClass(String name) {
        return (Class<T>) classes.get(name);
    }

    public Map<String, Class<?>> getClasses() {
        return classes;
    }

    public Supplier<Lookup> getLookupSupplier() {
        return lookupSupplier;
    }

    /**
     * Defines classes, each together with the classes nested in it: those that a rule declares, such as an
     * anonymous class, and those that the compiler adds, such as the one javac makes for a switch on an enum.
     */
    public  void define(Map<String, byte[]> byteCode) {
        for (String name : byteCode.keySet()) {
            if (hostOf(name, byteCode) != null) {
                continue;
            }
            Map<String, byte[]> unit = new TreeMap<>();
            byteCode.forEach((other, bytes) -> {
                if (other.equals(name) || name.equals(hostOf(other, byteCode))) {
                    unit.put(other, bytes);
                }
            });
            try {
                ClassEntry entry = new ClassEntry(name, unit);
                Class<?> known = entries.get(entry);
                if (known == null) {
                    known = defineUnit(name, unit);
                    entries.put(entry, known);
                }
                classes.put(name, known);
            } catch (Exception e) {
                throw new RuntimeException("Unable to instantiate Lambda", e);
            }
        }
    }

    /** @return the outermost class of the map that the given class is nested in, or null if there is none */
    private static String hostOf(String name, Map<String, byte[]> byteCode) {
        for (int i = name.indexOf('$'); i > 0; i = name.indexOf('$', i + 1)) {
            if (byteCode.containsKey(name.substring(0, i))) {
                return name.substring(0, i);
            }
        }
        return null;
    }

    private Class<?> defineUnit(String name, Map<String, byte[]> unit) throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = lookupSupplier.get();
        byte[] bytes = unit.get(name);
        // A class and those nested in it find each other by name, which a hidden class does not have.
        return unit.size() == 1 && canBeHidden(bytes)
               ? lookup.defineHiddenClass(bytes, true).lookupClass()
               : new EvaluatorClassLoader(lookup.lookupClass(), unit).loadClass(name);
    }

    /**
     * Forgets classes that {@link #define(Map)} was given, so that other bytecode can be defined under the
     * same names. For bytecode that turned out not to be usable.
     */
    public void discard(Map<String, byte[]> byteCode) {
        for (String name : byteCode.keySet()) {
            Class<?> discarded = classes.remove(name);
            if (discarded != null) {
                entries.values().removeIf(discarded::equals);
            }
        }
    }

    public Map<String, Class<?>> defineNamedClasses(Map<String, byte[]> byteCode) {
        ClassLoader           parent = lookupSupplier.get().lookupClass().getClassLoader();
        ByteArrayClassLoader  loader = new ByteArrayClassLoader(parent, byteCode);
        Map<String, Class<?>> result = new java.util.LinkedHashMap<>();
        for (String name : byteCode.keySet()) {
            try {
                Class<?> clazz = loader.loadClass(name);
                result.put(name, clazz);
                classes.put(name, clazz);
            } catch (ClassNotFoundException e) {
                throw new RuntimeException("Failed to load compiled class: " + name, e);
            }
        }
        return result;
    }

    /**
     * A hidden class cannot be found by name, but a lambda may need exactly that to reach its own body:
     * <ul>
     *     <li>before JDK 25, the JDK calls static lambda bodies by class name (mvel/mvel#721);</li>
     *     <li>on every JDK, a lambda that uses <code>this</code> names the class in its descriptor.</li>
     * </ul>
     * Both fail with a NoClassDefFoundError.
     */
    private static boolean canBeHidden(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        String self = reader.getClassName();
        boolean[] hidden = {true};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... args) {
                        for (Object arg : args) {
                            if (arg instanceof Handle body && body.getOwner().equals(self)
                                && (body.getTag() != Opcodes.H_INVOKESTATIC || !STATIC_LAMBDAS_WORK_IN_HIDDEN_CLASS)) {
                                hidden[0] = false;
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return hidden[0];
    }

    /**
     * Holds a class and those nested in it, so that they can be unloaded once they are no longer used, as a hidden
     * class can. Unlike a hidden class they have no access to package-private members outside of themselves.
     */
    private static final class EvaluatorClassLoader extends ClassLoader {
        private final Class<?>            host;
        private final Map<String, byte[]> unit;

        EvaluatorClassLoader(Class<?> host, Map<String, byte[]> unit) {
            super(host.getClassLoader());
            this.host = host;
            this.unit = unit;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!unit.containsKey(name)) {
                return super.loadClass(name, resolve);
            }
            // not the parent's class of that name, if it has one
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded != null ? loaded : findClass(name);
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = unit.get(name);
            if (bytes == null) {
                throw new ClassNotFoundException(name);
            }
            return defineClass(name, bytes, 0, bytes.length, host.getProtectionDomain());
        }
    }

    static class ByteArrayClassLoader extends ClassLoader {
        private final Map<String, byte[]> classBytes;

        ByteArrayClassLoader(ClassLoader parent, Map<String, byte[]> classBytes) {
            super(parent);
            this.classBytes = classBytes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classBytes.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            throw new ClassNotFoundException(name);
        }
    }

    /** What a class and those nested in it do, apart from their name and the debug information. */
    private static final class ClassEntry {
        private final List<byte[]> code = new ArrayList<>();
        private final int          hashCode;

        ClassEntry(String name, Map<String, byte[]> unit) throws IOException {
            int hash = 0;
            for (byte[] bytes : unit.values()) {
                byte[] nameless = withoutName(name.replace('.', '/'), bytes);
                code.add(nameless);
                hash = 31 * hash + Arrays.hashCode(nameless);
            }
            hashCode = hash;
        }

        /** Copies the class file, with the name taken out of the texts in its constant pool. */
        private static byte[] withoutName(String name, byte[] bytes) throws IOException {
            ClassWriter writer = new ClassWriter(0);
            new ClassReader(bytes).accept(writer, ClassReader.SKIP_DEBUG);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(writer.toByteArray()));

            ByteArrayOutputStream result = new ByteArrayOutputStream(bytes.length);
            DataOutputStream      out    = new DataOutputStream(result);
            Pattern               self   = Pattern.compile(Pattern.quote(name) + "(?![\\p{Alnum}_])");
            out.writeLong(in.readLong()); // magic number and version
            int constants = in.readUnsignedShort();
            out.writeShort(constants);
            for (int i = 1; i < constants; i++) {
                int tag = in.readUnsignedByte();
                out.writeByte(tag);
                switch (tag) {
                    case 1 -> out.writeUTF(self.matcher(in.readUTF()).replaceAll("?")); // Utf8
                    case 7, 8, 16, 19, 20 -> out.write(in.readNBytes(2)); // Class, String, MethodType, Module, Package
                    case 15 -> out.write(in.readNBytes(3)); // MethodHandle
                    case 5, 6 -> { // Long and Double, which count as two
                        out.write(in.readNBytes(8));
                        i++;
                    }
                    default -> out.write(in.readNBytes(4));
                }
            }
            in.transferTo(out);
            return result.toByteArray();
        }

        @Override
        public int hashCode() {
            return hashCode;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ClassEntry that && hashCode == that.hashCode && code.size() == that.code.size()
                   && IntStream.range(0, code.size()).allMatch(i -> Arrays.equals(code.get(i), that.code.get(i)));
        }
    }
}
