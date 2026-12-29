package org.mvel3.sandbox;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Types and members that no policy can grant, as they lead out of every sandbox. */
final class Forbidden {

    private static final Set<String> TYPES = Set.of(
            // classes, modules, processes, threads
            "java.lang.Class", "java.lang.ClassLoader", "java.lang.Module", "java.lang.ModuleLayer", "java.lang.System", "java.lang.Runtime",
            "java.lang.Process", "java.lang.ProcessBuilder", "java.lang.ProcessHandle", "java.lang.Thread", "java.lang.ThreadGroup",
            "java.lang.StackWalker", "java.util.ServiceLoader", "sun.misc.Unsafe", "org.mvel3.units.ReifiedType",
            // deserialisation, also when it is hidden in another object
            "java.io.ObjectInput", "java.io.ObjectInputStream", "java.io.ObjectStreamClass", "java.rmi.MarshalledObject",
            "java.security.SignedObject", "javax.crypto.SealedObject",
            // objects by name
            "java.rmi.Naming", "java.rmi.registry.Registry", "java.rmi.registry.LocateRegistry", "javax.naming.Context",
            "javax.management.MBeanServerConnection", "javax.management.MBeanServerFactory");

    /** With the packages below them. A test makes sure that each package of MVEL is here or known to be harmless. */
    static final List<String> PACKAGES = List.of(
            "java.lang.foreign", "java.lang.instrument", "java.lang.invoke", "java.lang.reflect", "java.beans",
            "javax.naming.spi", "javax.script", "javax.tools", "com.sun.tools", "jdk.internal", "jdk.jshell", "sun.reflect",
            "org.mvel3.bytecode", "org.mvel3.compiler", "org.mvel3.generator", "org.mvel3.interpreter", "org.mvel3.javacompiler",
            "org.mvel3.javalambda", "org.mvel3.lambdaextractor", "org.mvel3.maven", "org.mvel3.methodutils", "org.mvel3.oopath",
            "org.mvel3.operator", "org.mvel3.parser", "org.mvel3.sandbox", "org.mvel3.shadow", "org.mvel3.trait", "org.mvel3.transpiler",
            "org.mvel3.util");

    private static final Set<String> OBJECT_METHODS = Set.of("getClass", "wait", "notify", "notifyAll");

    private Forbidden() {}

    /** The forbidden type that this one is or extends, or null. */
    static Class<?> in(Class<?> type) {
        return in(type, new HashSet<>());
    }

    private static Class<?> in(Class<?> type, Set<Class<?>> seen) {
        if (type == null || !seen.add(type)) {return null;}
        if (type.isArray()) {return in(type.getComponentType(), seen);}
        if (isListed(type)) {return type;}
        Class<?> found = in(type.getSuperclass(), seen);
        for (Class<?> parent : type.getInterfaces()) {
            if (found == null) {found = in(parent, seen);}
        }
        return found;
    }

    private static boolean isListed(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (TYPES.contains(c.getName())) {return true;}
        }
        return isListed(type.getPackageName());
    }

    static boolean isListed(String name) {
        return name.equals("org.mvel3") || PACKAGES.stream().anyMatch(p -> name.equals(p) || name.startsWith(p + "."));
    }

    static boolean isForbidden(Method method) {
        return method.getDeclaringClass() == Object.class && OBJECT_METHODS.contains(method.getName());
    }
}
