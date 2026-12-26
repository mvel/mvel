package org.mvel3;

import org.mvel3.methodutils.MethodByteCodeExtractor;
import org.mvel3.methodutils.Murmur3F;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * This defines the classes. It ensures only one class exists for an equal set of blocks.
 */
public class ClassManager {
    private Map<String, Class<?>> classes;

    private Map<ClassEntry, ClassEntry> entries;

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

    public  void define(Map<String, byte[]> byteCode) {
        for (Map.Entry<String, byte[]> entry : byteCode.entrySet()) {
            try {
                ClassEntry newEntry = new ClassEntry(entry.getKey(), entry.getValue());
                ClassEntry existingEntry = entries.get(newEntry);
                if (existingEntry == null) {
                    entries.put(newEntry, newEntry);

                    MethodHandles.Lookup lookup = lookupSupplier.get();
                    Class<?> c = lookup.defineHiddenClass(entry.getValue(), true).lookupClass();

                    classes.put(entry.getKey(), c);
                }
            } catch (Exception e) {
                throw new RuntimeException("Unable to instantiate Lambda", e);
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


    public static class ClassEntry {
        private String name;
        private byte[] bytes;

        private String byteCode;

        private byte[] hash;

        private int hashCode;

        public ClassEntry(String name, byte[] bytes) {
            this.name = name;
            this.bytes = bytes;

            // TODO in the future this should use JavaParser AST, to avoid the compilation steps.
            this.byteCode = MethodByteCodeExtractor.extract("eval", bytes);

            Murmur3F murmur = new Murmur3F();
            murmur.update(byteCode.getBytes());

            // This murmur hash provides better hashcodes and earlier exit of equals testing
            hash = murmur.getValueBytesBigEndian();
            hashCode = Arrays.hashCode(hash);
        }

        public String getName() {
            return name;
        }

        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public int hashCode() {
            return hashCode;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }

            ClassEntry that = (ClassEntry) o;

            // Murmur hash comparison has high chance of uniqueness and should provide early exit if not equal
            if (!Arrays.equals(hash, that.hash)) {
                return false;
            }
            return byteCode.equals(that.byteCode);
        }

        @Override
        public String toString() {
            return "ClassEntry{" +
                   "name='" + name + '\'' +
                   '}';
        }
    }


}
