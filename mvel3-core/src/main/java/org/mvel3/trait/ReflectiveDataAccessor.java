package org.mvel3.trait;

import java.beans.Introspector;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

public class ReflectiveDataAccessor implements DataAccessor {

    private final ConcurrentHashMap<Class<?>, Map<String, Method>> getterCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Map<String, Method>> setterCache = new ConcurrentHashMap<>();
    // Kept apart from getterCache: propertyNames() must not depend on earlier lookups.
    private final ConcurrentHashMap<Class<?>, Map<String, Method>> bareNameGetterCache = new ConcurrentHashMap<>();

    @Override
    public Object get(Object target, String property) {
        Method getter = findGetter(target.getClass(), property);
        if (getter == null) {
            throw new TraitPropertyException(property, target.getClass().getSimpleName(), target);
        }
        try {
            return getter.invoke(target);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) { throw re; }
            if (cause instanceof Error err) { throw err; }
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new TraitPropertyException(property, target.getClass().getSimpleName(), target);
        }
    }

    @Override
    public void set(Object target, String property, Object value) {
        Method setter = findSetter(target.getClass(), property);
        if (setter == null) {
            throw new TraitPropertyException(property, target.getClass().getSimpleName(), target);
        }
        try {
            setter.invoke(target, value);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) { throw re; }
            if (cause instanceof Error err) { throw err; }
            throw new RuntimeException(cause);
        } catch (ReflectiveOperationException e) {
            throw new TraitPropertyException(property, target.getClass().getSimpleName(), target);
        }
    }

    @Override
    public boolean has(Object target, String property) {
        return findGetter(target.getClass(), property) != null;
    }

    @Override
    public Set<String> propertyNames(Object target) {
        return resolveGetters(target.getClass()).keySet();
    }

    private Method findGetter(Class<?> clazz, String property) {
        Method getter = resolveGetters(clazz).get(property);
        if (getter != null) {return getter;}
        return bareNameGetterCache.computeIfAbsent(clazz, c -> new ConcurrentHashMap<>())
                                  .computeIfAbsent(property, p -> findBareNameGetter(clazz, p));
    }

    private static Method findBareNameGetter(Class<?> clazz, String property) {
        try {
            Method m = clazz.getMethod(property);
            if (m.getReturnType() == void.class) {return null;}
            m.trySetAccessible();
            return m;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private Method findSetter(Class<?> clazz, String property) {
        return resolveSetters(clazz).get(property);
    }

    private Map<String, Method> resolveGetters(Class<?> clazz) {
        return getterCache.computeIfAbsent(clazz, this::buildGetterMap);
    }

    private Map<String, Method> resolveSetters(Class<?> clazz) {
        return setterCache.computeIfAbsent(clazz, this::buildSetterMap);
    }

    private Map<String, Method> buildGetterMap(Class<?> clazz) {
        // Reflection lists the methods in an unspecified order that can change from run to run. The order of the
        // properties shows, for example in the results of a graph pattern, so it has to be fixed:
        // record components as declared, everything else by name.
        Map<String, Method> getters = new LinkedHashMap<>();
        if (clazz.isRecord()) {
            for (java.lang.reflect.RecordComponent rc : clazz.getRecordComponents()) {
                Method accessor = rc.getAccessor();
                accessor.trySetAccessible();
                getters.put(rc.getName(), accessor);
            }
        }
        // A record can also declare get*/is* methods; its components take precedence.
        Map<String, Method> byName = new TreeMap<>();
        for (Method m : sortedMethods(clazz)) {
            if (m.getParameterCount() != 0 || m.getReturnType() == void.class) {continue;}
            if (clazz.isRecord() && m.getDeclaringClass() == Object.class) {continue;}
            String name = m.getName();
            if (name.startsWith("get") && name.length() > 3) {
                m.trySetAccessible();
                byName.putIfAbsent(Introspector.decapitalize(name.substring(3)), m);
            } else if (name.startsWith("is") && name.length() > 2
                       && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                m.trySetAccessible();
                byName.putIfAbsent(Introspector.decapitalize(name.substring(2)), m);
            }
        }
        byName.forEach(getters::putIfAbsent);
        return getters;
    }

    /** Sorted, so that the same method is found in every run if several fit, such as getX() and isX(). */
    private static List<Method> sortedMethods(Class<?> clazz) {
        List<Method> methods = new ArrayList<>(List.of(clazz.getMethods()));
        methods.sort(Comparator.comparing(Method::getName)
                               .thenComparing(Method::isBridge)
                               .thenComparing(m -> Arrays.toString(m.getParameterTypes()))
                               .thenComparing(m -> m.getReturnType().getName()));
        return methods;
    }

    private Map<String, Method> buildSetterMap(Class<?> clazz) {
        Map<String, Method> getters = resolveGetters(clazz);
        Map<String, Method> setters = new LinkedHashMap<>();
        for (Method m : sortedMethods(clazz)) {
            String name = m.getName();
            if (name.startsWith("set") && name.length() > 3 && m.getParameterCount() == 1) {
                String property = Introspector.decapitalize(name.substring(3));
                Method getter   = getters.get(property);
                // of several overloads, the one that takes what the getter returns
                if (getter != null && getter.getReturnType() == m.getParameterTypes()[0]) {
                    setters.put(property, m);
                } else {
                    setters.putIfAbsent(property, m);
                }
            }
        }
        return setters;
    }
}
