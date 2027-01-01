package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Type;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

public final class IrRuntime {

    private final Object[] frame;
    private final ClassLoader classLoader;
    private final Map<String, Ir.ClassDef> classes = new HashMap<>();
    private final Map<CallSiteKey, MethodHandle> handleCache;
    private Map<String, Object> staticFields = new HashMap<>();
    private java.util.Set<String> initializedClasses = new java.util.HashSet<>();

    public record CallSiteKey(String owner, String name, String descriptor) {}

    public IrRuntime(int frameSize, ClassLoader classLoader, Map<CallSiteKey, MethodHandle> handleCache) {
        this.frame = new Object[frameSize];
        this.classLoader = classLoader;
        this.handleCache = handleCache;
    }

    public Object[] frame() { return frame; }
    public ClassLoader classLoader() { return classLoader; }
    public Map<String, Ir.ClassDef> classes() { return classes; }

    public Map<CallSiteKey, MethodHandle> handleCache() { return handleCache; }
    public MethodHandle cachedHandle(CallSiteKey key) { return handleCache.get(key); }
    public void cacheHandle(CallSiteKey key, MethodHandle handle) { handleCache.put(key, handle); }

    public Object getStaticField(String owner, String name) { return staticFields.get(owner + "." + name); }
    public void setStaticField(String owner, String name, Object value) { staticFields.put(owner + "." + name, value); }
    public Map<String, Object> staticFields() { return staticFields; }
    public boolean isClassInitialized(String name) { return initializedClasses.contains(name); }
    public void markClassInitialized(String name) { initializedClasses.add(name); }

    public void shareStaticState(IrRuntime other) {
        this.staticFields = other.staticFields;
        this.initializedClasses = other.initializedClasses;
        this.evaluatorFields = other.evaluatorFields;
        this.classInitFlag = other.classInitFlag;
    }

    private Map<String, Object> evaluatorFields = new HashMap<>();

    public void setEvaluatorField(String name, Object value) {evaluatorFields.put(name, value);}

    public Object getEvaluatorField(String name)             {return evaluatorFields.get(name);}

    public boolean hasEvaluatorField(String name)            {return evaluatorFields.containsKey(name);}

    private boolean[] classInitFlag = new boolean[1];

    public boolean isInClassInit()        {return classInitFlag[0];}

    public void setInClassInit(boolean v) {classInitFlag[0] = v;}


    public Class<?> resolveClass(String internalName) {
        if (classes.containsKey(internalName)) {
            return Object.class;
        }
        if (internalName.startsWith("[")) {
            Type arrayType = Type.getType(internalName);
            return resolveArrayType(arrayType);
        }
        try {
            return Class.forName(internalName.replace('/', '.'), false, classLoader);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Cannot resolve: " + internalName, e);
        }
    }

    public Class<?> resolveType(Type type) {
        return switch (type.getSort()) {
            case Type.VOID -> void.class;
            case Type.BOOLEAN -> boolean.class;
            case Type.BYTE -> byte.class;
            case Type.CHAR -> char.class;
            case Type.SHORT -> short.class;
            case Type.INT -> int.class;
            case Type.LONG -> long.class;
            case Type.FLOAT -> float.class;
            case Type.DOUBLE -> double.class;
            case Type.ARRAY -> resolveArrayType(type);
            default -> resolveClass(type.getInternalName());
        };
    }

    private Class<?> resolveArrayType(Type type) {
        Type elementType = type.getElementType();
        if (elementType.getSort() == Type.OBJECT && classes.containsKey(elementType.getInternalName())) {
            int dimensions = type.getDimensions();
            Class<?> base = Object.class;
            if (dimensions == 1) {
                return Object[].class;
            }
            int[] dims = new int[dimensions];
            return java.lang.reflect.Array.newInstance(base, dims).getClass();
        }
        try {
            return Class.forName(type.getDescriptor().replace('/', '.'), false, classLoader);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Cannot resolve array type: " + type, e);
        }
    }

    public MethodHandle resolveMethod(String owner, String name, String descriptor) {
        var          key    = new CallSiteKey(owner, name, descriptor);
        MethodHandle cached = handleCache.get(key);
        if (cached != null) {return cached;}

        Class<?>   ownerClass = resolveClass(owner);
        Type[]     argTypes   = Type.getArgumentTypes(descriptor);
        Class<?>[] paramTypes = new Class<?>[argTypes.length];
        for (int i = 0; i < argTypes.length; i++) {
            paramTypes[i] = resolveType(argTypes[i]);
        }

        try {
            Method method = findMethod(ownerClass, name, paramTypes);
            method.setAccessible(true);
            MethodHandle handle = MethodHandles.lookup().unreflect(method);
            if (handle.isVarargsCollector()) {
                handle = handle.asFixedArity();
            }
            handleCache.put(key, handle);
            return handle;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot resolve method: " + owner + "." + name + descriptor, e);
        }
    }

    private static Method findMethod(Class<?> clazz, String name, Class<?>[] paramTypes) throws NoSuchMethodException {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, paramTypes);
            } catch (NoSuchMethodException ignored) {}
        }
        for (Class<?> iface : getAllInterfaces(clazz)) {
            try {
                return iface.getDeclaredMethod(name, paramTypes);
            } catch (NoSuchMethodException ignored) {}
        }
        if (clazz.isInterface()) {
            try {
                return Object.class.getDeclaredMethod(name, paramTypes);
            } catch (NoSuchMethodException ignored) {}
        }
        throw new NoSuchMethodException(clazz.getName() + "." + name);
    }

    private static java.util.Set<Class<?>> getAllInterfaces(Class<?> clazz) {
        var result = new java.util.LinkedHashSet<Class<?>>();
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            for (Class<?> iface : c.getInterfaces()) {
                result.add(iface);
                result.addAll(getAllInterfaces(iface));
            }
        }
        return result;
    }

    public MethodHandle resolveConstructor(String owner, String descriptor) {
        var          key    = new CallSiteKey(owner, "<init>", descriptor);
        MethodHandle cached = handleCache.get(key);
        if (cached != null) {return cached;}

        Class<?>   ownerClass = resolveClass(owner);
        Type[]     argTypes   = Type.getArgumentTypes(descriptor);
        Class<?>[] paramTypes = new Class<?>[argTypes.length];
        for (int i = 0; i < argTypes.length; i++) {
            paramTypes[i] = resolveType(argTypes[i]);
        }

        try {
            Constructor<?> ctor = ownerClass.getDeclaredConstructor(paramTypes);
            ctor.setAccessible(true);
            MethodHandle handle = MethodHandles.lookup().unreflectConstructor(ctor);
            if (handle.isVarargsCollector()) {
                handle = handle.asFixedArity();
            }
            handleCache.put(key, handle);
            return handle;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot resolve constructor: " + owner + descriptor, e);
        }
    }

    public MethodHandle resolveFieldGetter(String owner, String name) {
        var key = new CallSiteKey(owner, name, "get");
        MethodHandle cached = handleCache.get(key);
        if (cached != null) return cached;

        try {
            Class<?> ownerClass = resolveClass(owner);
            Field field = findField(ownerClass, name);
            field.setAccessible(true);
            MethodHandle handle = MethodHandles.lookup().unreflectGetter(field);
            handleCache.put(key, handle);
            return handle;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot resolve field: " + owner + "." + name, e);
        }
    }

    public MethodHandle resolveFieldSetter(String owner, String name) {
        var key = new CallSiteKey(owner, name, "set");
        MethodHandle cached = handleCache.get(key);
        if (cached != null) return cached;

        try {
            Class<?> ownerClass = resolveClass(owner);
            Field field = findField(ownerClass, name);
            field.setAccessible(true);
            MethodHandle handle = MethodHandles.lookup().unreflectSetter(field);
            handleCache.put(key, handle);
            return handle;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Cannot resolve field: " + owner + "." + name, e);
        }
    }

    private static Field findField(Class<?> clazz, String name) throws NoSuchFieldException {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(clazz.getName() + "." + name);
    }
}
