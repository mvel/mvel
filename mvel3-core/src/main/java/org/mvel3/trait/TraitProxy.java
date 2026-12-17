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
