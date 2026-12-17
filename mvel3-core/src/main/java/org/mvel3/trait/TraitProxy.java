package org.mvel3.trait;

import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.List;

public final class TraitProxy {

    private TraitProxy() {}

    public static Object create(MetaModel metaModel, String typeName, Object target) {
        if (target == null) return null;

        TypeDescriptor td = metaModel.getType(typeName);
        if (td == null) {
            throw new TraitConfigurationException("Type not registered in MetaModel: " + typeName);
        }

        DataAccessor accessor = metaModel.findAccessor(target);
        if (accessor == null) {
            throw new TraitConfigurationException(
                    "No DataAccessor registered for target type: " + target.getClass().getName());
        }

        if (td.javaType() != null && td.javaType().isInterface()) {
            return createInterfaceProxy(metaModel, td, accessor, target);
        }

        if (td.javaType() != null && Modifier.isAbstract(td.javaType().getModifiers())) {
            AbstractClassProxyFactory factory = metaModel.getAbstractClassProxyFactory();
            if (factory == null) {
                throw new TraitConfigurationException(
                        "Abstract class proxying requires an AbstractClassProxyFactory (e.g. ByteBuddy module)");
            }
            return factory.create(metaModel, td, accessor, target);
        }

        return new TraitView(target, td, accessor);
    }

    private static final MetaModel AUTO_META_MODEL = new MetaModel();

    static {
        AUTO_META_MODEL.registerAccessor(java.util.Map.class, new MapDataAccessor());
    }

    public static Object autoCast(Class<?> type, Object value) {
        if (value == null) {return null;}
        if (type.isInstance(value)) {return value;}
        if (!type.isInterface() || !(value instanceof java.util.Map)) {
            return null;
        }
        registerInterfaceTree(type);
        return create(AUTO_META_MODEL, type.getSimpleName(), value);
    }

    private static void registerInterfaceTree(Class<?> iface) {
        String name = iface.getSimpleName();
        if (AUTO_META_MODEL.getType(name) != null) {return;}
        for (java.lang.reflect.Method m : iface.getMethods()) {
            if (m.isDefault() || m.getParameterCount() != 0 || m.getReturnType() == void.class) {continue;}
            Class<?> returnType = m.getReturnType();
            if (returnType.isInterface() && returnType != java.lang.Iterable.class
                && !returnType.getPackageName().startsWith("java.")) {
                registerInterfaceTree(returnType);
            }
        }
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter();
        TypeDescriptor         td      = adapter.fromSource(iface);
        synchronized (AUTO_META_MODEL) {
            if (AUTO_META_MODEL.getType(name) == null) {
                AUTO_META_MODEL.register(td);
            }
        }
    }


    private static Object createInterfaceProxy(MetaModel metaModel, TypeDescriptor td, DataAccessor accessor, Object target) {
        List<Class<?>> interfaces = metaModel.collectJavaInterfaces(td.name());
        if (!interfaces.contains(TraitProxied.class)) {
            interfaces.add(TraitProxied.class);
        }

        TraitInvocationHandler handler = new TraitInvocationHandler(metaModel, td, accessor, target);
        return Proxy.newProxyInstance(
                td.javaType().getClassLoader(),
                interfaces.toArray(new Class<?>[0]),
                handler);
    }
}
