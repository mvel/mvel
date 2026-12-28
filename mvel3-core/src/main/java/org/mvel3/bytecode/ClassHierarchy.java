/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.bytecode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the backend needs to know about classes it does not compile: which class extends which, and what is
 * an interface. It is asked by internal name ({@code java/util/List}).
 *
 * <p>Classes are looked up through a class loader without initialising them. A class that is being compiled
 * in the same run cannot be loaded yet, so it is registered by name with its superclass; or, where classes are
 * nested, stands in for itself as a {@linkplain #defineStub stub}.
 */
public final class ClassHierarchy {

    private static final String OBJECT = "java/lang/Object";

    private final ClassLoader classLoader;
    /** Classes under compilation: internal name to internal name of the superclass. */
    private final Map<String, String> pendingSuper = new HashMap<>();
    private final Map<String, Boolean> pendingInterface = new HashMap<>();
    private final Map<String, List<String>> pendingInterfaces = new HashMap<>();
    private final Map<String, Class<?>> loaded = new HashMap<>();
    private StubLoader stubs;

    /** Holds the stubs of one compilation, and nothing that ever runs. */
    private static final class StubLoader extends ClassLoader {
        StubLoader(ClassLoader parent) {
            super(parent);
        }

        Class<?> define(String name, byte[] bytes) {
            Class<?> c = defineClass(name, bytes, 0, bytes.length);
            resolveClass(c);
            return c;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            Class<?> own = findLoadedClass(name); // before the parent, which may have a class of an earlier compilation by that name
            return own != null ? own : super.loadClass(name, resolve);
        }
    }

    public ClassHierarchy(ClassLoader classLoader) {
        this.classLoader = classLoader != null ? classLoader : ClassHierarchy.class.getClassLoader();
    }

    public void register(String internalName, String superInternalName, boolean isInterface) {
        pendingSuper.put(internalName, superInternalName == null ? OBJECT : superInternalName);
        pendingInterface.put(internalName, isInterface);
    }

    public record ClassInfo(int access, String superName, List<String> interfaces, String signature) {}

    public void registerUnit(String internalName, ClassInfo info) {
        pendingSuper.put(internalName, info.superName() == null ? OBJECT : info.superName());
        pendingInterface.put(internalName, (info.access() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0);
        pendingInterfaces.put(internalName, info.interfaces() != null ? info.interfaces() : List.of());
    }

    /**
     * Makes a class known that is being compiled: from here on {@link #load} gives a class with its members, but
     * without code. The JVM checks it as it does any class: that it extends no final class, for one.
     *
     * @throws LinkageError if there can be no such class
     */
    void defineStub(String internalName, byte[] bytes) {
        if (stubs == null) {
            stubs = new StubLoader(classLoader);
        }
        loaded.put(internalName, stubs.define(internalName.replace('/', '.'), bytes));
    }

    /** Whether it stands for a class that is being compiled. */
    static boolean isStub(Class<?> c) {
        return c.getClassLoader() instanceof StubLoader;
    }

    /** The class, or null if it cannot be loaded. */
    public Class<?> load(String internalName) {
        if (loaded.containsKey(internalName)) {
            return loaded.get(internalName);
        }
        Class<?> c;
        try {
            c = Class.forName(internalName.replace('/', '.'), false, classLoader);
        } catch (ClassNotFoundException | LinkageError e) {
            c = null;
        }
        loaded.put(internalName, c);
        return c;
    }

    /** True, false, or null when the class is not known. */
    public Boolean isInterface(String internalName) {
        Boolean pending = pendingInterface.get(internalName);
        if (pending != null) {
            return pending;
        }
        Class<?> c = load(internalName);
        return c == null ? null : c.isInterface();
    }

    /** Whether a value of type {@code sub} may be used where {@code sup} is expected, as far as is known. False when unknown. */
    public boolean isSubtype(String sub, String sup) {
        if (sub.equals(sup) || OBJECT.equals(sup)) {
            return true;
        }
        if (sub.startsWith("[") || sup.startsWith("[")) {
            return false;
        }
        String pending = pendingSuper.get(sub);
        if (pending != null) {
            if (isSubtype(pending, sup)) {
                return true;
            }
            List<String> ifaces = pendingInterfaces.get(sub);
            if (ifaces != null) {
                for (String iface : ifaces) {
                    if (isSubtype(iface, sup)) {
                        return true;
                    }
                }
            }
            return false;
        }
        Class<?> a = load(sub);
        Class<?> b = load(sup);
        return a != null && b != null && b.isAssignableFrom(a);
    }

    /** Whether an exception must be caught or declared. */
    public boolean isChecked(String exception) {
        return !isSubtype(exception, "java/lang/RuntimeException") && !isSubtype(exception, "java/lang/Error");
    }

    /**
     * The nearest class that both are or extend. The verifier asks this where two branches meet with values
     * of different classes; it does not check interfaces, so for those, and for anything unknown, Object is
     * the answer.
     */
    public String commonSuperClass(String type1, String type2) {
        if (type1.equals(type2)) {
            return type1;
        }
        if (isSubtype(type2, type1) && !Boolean.TRUE.equals(isInterface(type1))) {
            return type1;
        }
        if (isSubtype(type1, type2) && !Boolean.TRUE.equals(isInterface(type2))) {
            return type2;
        }
        if (Boolean.TRUE.equals(isInterface(type1)) || Boolean.TRUE.equals(isInterface(type2))) {
            return OBJECT;
        }
        String s = superOf(type1);
        while (s != null && !OBJECT.equals(s)) {
            if (isSubtype(type2, s)) {
                return s;
            }
            s = superOf(s);
        }
        return OBJECT;
    }

    private String superOf(String internalName) {
        String pending = pendingSuper.get(internalName);
        if (pending != null) {
            return pending;
        }
        Class<?> c = load(internalName);
        if (c == null || c.getSuperclass() == null) {
            return null;
        }
        return c.getSuperclass().getName().replace('.', '/');
    }
}
