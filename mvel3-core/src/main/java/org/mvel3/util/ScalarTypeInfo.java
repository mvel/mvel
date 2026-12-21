package org.mvel3.util;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.RecordComponent;
import java.util.concurrent.ConcurrentHashMap;

public class ScalarTypeInfo {

    public enum PrimitiveLane { DOUBLE, LONG, BOOLEAN }

    private static final ConcurrentHashMap<Class<?>, ScalarTypeInfo> CACHE = new ConcurrentHashMap<>();

    private final Class<?> wrapperType;
    private final Class<?> primitiveType;
    private final PrimitiveLane lane;
    private final String componentName;
    private final MethodHandle extractor;
    private final MethodHandle reconstructor;

    private ScalarTypeInfo(Class<?> wrapperType, Class<?> primitiveType,
                           PrimitiveLane lane, String componentName,
                           MethodHandle extractor, MethodHandle reconstructor) {
        this.wrapperType = wrapperType;
        this.primitiveType = primitiveType;
        this.lane = lane;
        this.componentName = componentName;
        this.extractor = extractor;
        this.reconstructor = reconstructor;
    }

    public static ScalarTypeInfo of(Class<?> type) {
        if (!type.isRecord()) return null;
        RecordComponent[] components = type.getRecordComponents();
        if (components.length != 1) return null;
        Class<?> componentType = components[0].getType();
        if (!componentType.isPrimitive()) return null;
        return CACHE.computeIfAbsent(type, ScalarTypeInfo::build);
    }

    public PrimitiveLane lane() { return lane; }
    public String componentName() { return componentName; }
    public Class<?> wrapperType() { return wrapperType; }
    public Class<?> primitiveType() { return primitiveType; }

    public double extractDouble(Object wrapper) {
        try {
            return (double) extractor.invoke(wrapper);
        } catch (Throwable t) { throw rethrow(t); }
    }

    public long extractLong(Object wrapper) {
        try {
            return (long) extractor.invoke(wrapper);
        } catch (Throwable t) { throw rethrow(t); }
    }

    public boolean extractBoolean(Object wrapper) {
        try {
            return (boolean) extractor.invoke(wrapper);
        } catch (Throwable t) { throw rethrow(t); }
    }

    public Object reconstructDouble(double value) {
        try {
            return reconstructor.invoke(value);
        } catch (Throwable t) { throw rethrow(t); }
    }

    public Object reconstructLong(long value) {
        try {
            return reconstructor.invoke(value);
        } catch (Throwable t) { throw rethrow(t); }
    }

    public Object reconstructBoolean(boolean value) {
        try {
            return reconstructor.invoke(value);
        } catch (Throwable t) { throw rethrow(t); }
    }

    private static ScalarTypeInfo build(Class<?> type) {
        try {
            RecordComponent rc = type.getRecordComponents()[0];
            Class<?> prim = rc.getType();
            PrimitiveLane lane = laneFor(prim);

            MethodHandles.Lookup lookup;
            try {
                lookup = MethodHandles.publicLookup();
                lookup.unreflect(rc.getAccessor());
            } catch (IllegalAccessException e) {
                lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
            }
            MethodHandle extractor = lookup.unreflect(rc.getAccessor());
            extractor = widenExtractor(extractor, prim, lane);

            MethodHandle reconstructor = lookup
                    .unreflectConstructor(type.getDeclaredConstructor(prim));
            reconstructor = widenReconstructor(reconstructor, prim, lane);

            return new ScalarTypeInfo(type, prim, lane, rc.getName(), extractor, reconstructor);
        } catch (Exception e) {
            throw new RuntimeException("Failed to build ScalarTypeInfo for " + type.getName(), e);
        }
    }

    private static PrimitiveLane laneFor(Class<?> prim) {
        if (prim == double.class || prim == float.class) return PrimitiveLane.DOUBLE;
        if (prim == boolean.class) return PrimitiveLane.BOOLEAN;
        return PrimitiveLane.LONG;
    }

    private static MethodHandle widenExtractor(MethodHandle mh, Class<?> prim, PrimitiveLane lane) {
        return switch (lane) {
            case DOUBLE -> prim == float.class
                    ? mh.asType(MethodType.methodType(double.class, mh.type().parameterType(0)))
                    : mh;
            case LONG -> prim != long.class
                    ? mh.asType(MethodType.methodType(long.class, mh.type().parameterType(0)))
                    : mh;
            case BOOLEAN -> mh;
        };
    }

    private static MethodHandle widenReconstructor(MethodHandle mh, Class<?> prim, PrimitiveLane lane) {
        return switch (lane) {
            case DOUBLE -> prim == float.class
                    ? MethodHandles.explicitCastArguments(mh, MethodType.methodType(mh.type().returnType(), double.class))
                    : mh;
            case LONG -> prim != long.class
                    ? MethodHandles.explicitCastArguments(mh, MethodType.methodType(mh.type().returnType(), long.class))
                    : mh;
            case BOOLEAN -> mh;
        };
    }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException re) return re;
        if (t instanceof Error err) throw err;
        return new RuntimeException(t);
    }
}
