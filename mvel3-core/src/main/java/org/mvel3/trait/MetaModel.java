package org.mvel3.trait;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class MetaModel {
    public static MetaModel fromJson(java.nio.file.Path path) {
        return JsonSchemaLoader.load(path);
    }


    private final    ConcurrentHashMap<String, TypeDescriptor>   typesByName      = new ConcurrentHashMap<>();
    private final    ConcurrentHashMap<Class<?>, TypeDescriptor> typesByClass     = new ConcurrentHashMap<>();
    private final    ConcurrentHashMap<Class<?>, DataAccessor>   accessorRegistry = new ConcurrentHashMap<>();
    private volatile AbstractClassProxyFactory                   abstractClassProxyFactory;
    private volatile DispatchStrategy                                dispatchStrategy = DispatchStrategy.JDK_PROXY;
    private final    ConcurrentHashMap<RoutingCacheKey, RoutingTable> routingCache = new ConcurrentHashMap<>();

    private record RoutingCacheKey(String typeName, Class<?> coreClass) {}

    public RoutingTable getOrBuildRoutingTable(TypeDescriptor td, Class<?> coreClass) {
        return routingCache.computeIfAbsent(
            new RoutingCacheKey(td.name(), coreClass),
            k -> {
                Map<String, PropertyDescriptor> allProps = collectAllProperties(td.name());
                TypeDescriptor flat = new TypeDescriptor(td.name(), td.javaType(), allProps, td.supertypes());
                return RoutingTable.build(flat, coreClass, collectJavaInterfaces(td.name()));
            });
    }

    private Map<String, PropertyDescriptor> collectAllProperties(String typeName) {
        Map<String, PropertyDescriptor> result = new LinkedHashMap<>();
        collectAllPropertiesWalk(typeName, result, new HashSet<>());
        return result;
    }

    private void collectAllPropertiesWalk(String typeName, Map<String, PropertyDescriptor> result, Set<String> visited) {
        if (!visited.add(typeName)) {return;}
        TypeDescriptor td = typesByName.get(typeName);
        if (td == null) {return;}
        for (String supertype : td.supertypes()) {
            collectAllPropertiesWalk(supertype, result, visited);
        }
        result.putAll(td.properties());
    }

    public void register(TypeDescriptor type) {
        if (typesByName.containsKey(type.name())) {
            throw new IllegalArgumentException("Type already registered: " + type.name());
        }
        for (String supertype : type.supertypes()) {
            if (!typesByName.containsKey(supertype)) {
                throw new IllegalStateException("Supertype '" + supertype + "' must be registered before '" + type.name() + "'");
            }
        }
        if (type.javaType() != null) {
            if (typesByClass.containsKey(type.javaType())) {
                throw new IllegalArgumentException("Java type already registered: " + type.javaType().getName());
            }
            typesByClass.put(type.javaType(), type);
        }
        typesByName.put(type.name(), type);
    }

    public void linkJavaType(String name, Class<?> javaType) {
        TypeDescriptor existing = typesByName.get(name);
        if (existing == null) {
            throw new IllegalArgumentException("Type not registered: " + name);
        }
        if (existing.javaType() != null) {
            throw new IllegalStateException(
                    "Type '" + name + "' already has javaType: " + existing.javaType().getName());
        }
        TypeDescriptor linked = new TypeDescriptor(
                existing.name(), javaType, existing.properties(), existing.supertypes());
        typesByName.put(name, linked);
        typesByClass.put(javaType, linked);
    }

    public void linkCompanionClasses(Set<String> companionFqns, Map<String, Class<?>> loadedClasses) {
        for (String fqn : companionFqns) {
            Class<?> clazz = loadedClasses.get(fqn);
            if (clazz != null) {
                linkJavaType(fqn, clazz);
            }
        }
    }


    public TypeDescriptor getType(String name) {
        return typesByName.get(name);
    }

    public TypeDescriptor getTypeForClass(Class<?> clazz) {
        return typesByClass.get(clazz);
    }

    public void registerAccessor(Class<?> targetType, DataAccessor accessor) {
        accessorRegistry.put(targetType, accessor);
    }

    public DataAccessor findAccessor(Object target) {
        if (target == null) {return null;}
        Class<?>     clazz    = target.getClass();
        DataAccessor accessor = accessorRegistry.get(clazz);
        if (accessor != null) {return accessor;}
        for (Class<?> superclass = clazz.getSuperclass(); superclass != null; superclass = superclass.getSuperclass()) {
            accessor = accessorRegistry.get(superclass);
            if (accessor != null) {return accessor;}
        }
        for (Class<?> iface : getAllInterfaces(clazz)) {
            accessor = accessorRegistry.get(iface);
            if (accessor != null) {return accessor;}
        }
        return null;
    }

    public boolean isSubtype(String typeName, String supertypeName) {
        if (typeName.equals(supertypeName)) {return true;}
        return isSubtypeWalk(typeName, supertypeName, new HashSet<>());
    }

    public PropertyDescriptor findProperty(String typeName, String propertyName) {
        TypeDescriptor td = typesByName.get(typeName);
        if (td == null) {return null;}
        PropertyDescriptor prop = td.properties().get(propertyName);
        if (prop != null) {return prop;}
        for (String supertype : td.supertypes()) {
            prop = findProperty(supertype, propertyName);
            if (prop != null) {return prop;}
        }
        return null;
    }

    public List<Class<?>> collectJavaInterfaces(String typeName) {
        List<Class<?>> result = new ArrayList<>();
        collectJavaInterfacesWalk(typeName, result, new HashSet<>());
        return result;
    }

    public void setAbstractClassProxyFactory(AbstractClassProxyFactory factory) {
        this.abstractClassProxyFactory = factory;
    }

    public AbstractClassProxyFactory getAbstractClassProxyFactory() {
        return abstractClassProxyFactory;
    }

    public void setDispatchStrategy(DispatchStrategy strategy) {
        this.dispatchStrategy = strategy;
    }

    public DispatchStrategy getDispatchStrategy() {
        return dispatchStrategy;
    }

    private boolean isSubtypeWalk(String typeName, String supertypeName, Set<String> visited) {
        if (!visited.add(typeName)) {return false;}
        TypeDescriptor td = typesByName.get(typeName);
        if (td == null) {return false;}
        for (String supertype : td.supertypes()) {
            if (supertype.equals(supertypeName) || isSubtypeWalk(supertype, supertypeName, visited)) {
                return true;
            }
        }
        return false;
    }

    private void collectJavaInterfacesWalk(String typeName, List<Class<?>> result, Set<String> visited) {
        if (!visited.add(typeName)) {return;}
        TypeDescriptor td = typesByName.get(typeName);
        if (td == null) {return;}
        if (td.javaType() != null && td.javaType().isInterface()) {
            result.add(td.javaType());
        }
        for (String supertype : td.supertypes()) {
            collectJavaInterfacesWalk(supertype, result, visited);
        }
    }

    private static List<Class<?>> getAllInterfaces(Class<?> clazz) {
        List<Class<?>>  result = new ArrayList<>();
        Queue<Class<?>> queue  = new LinkedList<>();
        queue.add(clazz);
        Set<Class<?>> visited = new HashSet<>();
        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            for (Class<?> iface : current.getInterfaces()) {
                if (visited.add(iface)) {
                    result.add(iface);
                    queue.add(iface);
                }
            }
            if (current.getSuperclass() != null) {
                queue.add(current.getSuperclass());
            }
        }
        return result;
    }
}
