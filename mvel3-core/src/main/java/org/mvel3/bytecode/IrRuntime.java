package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;

import java.lang.invoke.MethodHandle;
import java.util.HashMap;
import java.util.Map;

public final class IrRuntime {

    private final Object[] frame;
    private final ClassLoader classLoader;
    private final Map<String, Ir.ClassDef> classes = new HashMap<>();
    private final Map<CallSiteKey, MethodHandle> handleCache;

    public record CallSiteKey(String owner, String name, String descriptor) {}

    public IrRuntime(int frameSize, ClassLoader classLoader, Map<CallSiteKey, MethodHandle> handleCache) {
        this.frame = new Object[frameSize];
        this.classLoader = classLoader;
        this.handleCache = handleCache;
    }

    public Object[] frame() { return frame; }
    public ClassLoader classLoader() { return classLoader; }
    public Map<String, Ir.ClassDef> classes() { return classes; }

    public MethodHandle cachedHandle(CallSiteKey key) { return handleCache.get(key); }
    public void cacheHandle(CallSiteKey key, MethodHandle handle) { handleCache.put(key, handle); }

    public Class<?> resolveClass(String internalName) {
        try {
            return Class.forName(internalName.replace('/', '.'), false, classLoader);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Cannot resolve: " + internalName, e);
        }
    }
}
