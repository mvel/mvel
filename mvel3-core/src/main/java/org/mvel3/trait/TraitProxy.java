package org.mvel3.trait;

import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.List;

public final class TraitProxy {

    private TraitProxy() {}

    public static Object create(MetaModel metaModel, String typeName, Object target) {
        if (target == null) return null;
        if (target instanceof CoreDynamicHolder cdh) {
            return create(metaModel, typeName, cdh.core(), cdh.dynamicStore());
        }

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
    private static volatile boolean providersLoaded = false;

    private static void ensureProvidersLoaded() {
        if (providersLoaded) return;
        synchronized (AUTO_META_MODEL) {
            if (providersLoaded) return;
            AUTO_META_MODEL.registerAccessor(java.util.Map.class, new MapDataAccessor());
            for (DataAccessorProvider provider : java.util.ServiceLoader.load(DataAccessorProvider.class)) {
                provider.registerOn(AUTO_META_MODEL);
            }
            providersLoaded = true;
        }
    }

    public static Object autoCast(Class<?> type, Object value) {
        if (value == null) {return null;}
        if (type.isInstance(value)) {return value;}
        if (!type.isInterface()) {return null;}
        ensureProvidersLoaded();
        if (AUTO_META_MODEL.findAccessor(value) == null) {return null;}
        registerInterfaceTree(type);
        return create(AUTO_META_MODEL, AUTO_META_MODEL.getTypeForClass(type).name(), value);
    }

    public static Object autoCast(Class<?>[] types, Object value) {
        if (value == null) {return null;}
        if (types.length == 0) {return value;}
        if (types.length == 1) {return autoCast(types[0], value);}
        ensureProvidersLoaded();
        if (AUTO_META_MODEL.findAccessor(value) == null) {return null;}
        java.util.List<Class<?>> interfaces = new java.util.ArrayList<>();
        for (Class<?> type : types) {
            if (!type.isInterface()) {return null;}
            registerInterfaceTree(type);
            if (!interfaces.contains(type)) {interfaces.add(type);}
        }
        if (!interfaces.contains(TraitProxied.class)) {interfaces.add(TraitProxied.class);}
        DataAccessor accessor = AUTO_META_MODEL.findAccessor(value);
        TypeDescriptor firstTd = AUTO_META_MODEL.getTypeForClass(types[0]);
        TraitInvocationHandler handler = new TraitInvocationHandler(AUTO_META_MODEL, firstTd, accessor, value);
        return Proxy.newProxyInstance(
                types[0].getClassLoader(),
                interfaces.toArray(new Class<?>[0]),
                handler);
    }

    private static void registerInterfaceTree(Class<?> iface) {
        if (AUTO_META_MODEL.getTypeForClass(iface) != null) {return;}
        for (java.lang.reflect.Method m : iface.getMethods()) {
            if (m.isDefault() || m.getParameterCount() != 0 || m.getReturnType() == void.class) {continue;}
            Class<?> returnType = m.getReturnType();
            if (returnType.isInterface() && returnType != java.lang.Iterable.class
                && !returnType.getPackageName().startsWith("java.")) {
                registerInterfaceTree(returnType);
            }
        }
        InterfaceSchemaAdapter adapter = new InterfaceSchemaAdapter(true);
        TypeDescriptor         td      = adapter.fromSource(iface, iface.getName());
        synchronized (AUTO_META_MODEL) {
            if (AUTO_META_MODEL.getTypeForClass(iface) == null) {
                AUTO_META_MODEL.register(td);
            }
        }
    }


    public static Object create(MetaModel metaModel, String typeName,
                                 Object core, Object dynamicStore) {
        if (core == null) return null;
        if (dynamicStore == null) {
            throw new IllegalArgumentException(
                "dynamicStore must not be null; use create(MetaModel, typeName, target) "
                + "for single-target proxying");
        }

        TypeDescriptor td = metaModel.getType(typeName);
        if (td == null) {
            throw new TraitConfigurationException("Type not registered in MetaModel: " + typeName);
        }

        DataAccessor coreAccessor = metaModel.findAccessor(core);
        if (coreAccessor == null) {
            throw new TraitConfigurationException(
                "No DataAccessor registered for core type: " + core.getClass().getName());
        }

        DataAccessor dynamicAccessor = metaModel.findAccessor(dynamicStore);
        if (dynamicAccessor == null) {
            throw new TraitConfigurationException(
                "No DataAccessor registered for dynamic store type: " + dynamicStore.getClass().getName());
        }

        RoutingTable routing = metaModel.getOrBuildRoutingTable(td, core.getClass());
        routing.validateRequired(td, metaModel, dynamicAccessor, dynamicStore);

        if (td.javaType() != null && td.javaType().isInterface()) {
            return createCoreInterfaceProxy(metaModel, td, routing,
                core, coreAccessor, dynamicStore, dynamicAccessor);
        }

        if (td.javaType() != null && Modifier.isAbstract(td.javaType().getModifiers())) {
            AbstractClassProxyFactory factory = metaModel.getAbstractClassProxyFactory();
            if (factory == null) {
                throw new TraitConfigurationException(
                    "Abstract class proxying requires an AbstractClassProxyFactory");
            }
            return factory.create(metaModel, td, routing,
                core, coreAccessor, dynamicStore, dynamicAccessor);
        }

        return new TraitView(dynamicStore, td, dynamicAccessor);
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

    private static Object createCoreInterfaceProxy(MetaModel metaModel, TypeDescriptor td,
            RoutingTable routing, Object core, DataAccessor coreAccessor,
            Object dynamicStore, DataAccessor dynamicAccessor) {
        List<Class<?>> interfaces = metaModel.collectJavaInterfaces(td.name());
        if (!interfaces.contains(CoreDynamicProxied.class)) {
            interfaces.add(CoreDynamicProxied.class);
        }
        interfaces.remove(TraitProxied.class);

        CoreTraitInvocationHandler handler = new CoreTraitInvocationHandler(
            metaModel, td, routing, core, coreAccessor, dynamicStore, dynamicAccessor);
        return Proxy.newProxyInstance(
                td.javaType().getClassLoader(),
                interfaces.toArray(new Class<?>[0]),
                handler);
    }
}
