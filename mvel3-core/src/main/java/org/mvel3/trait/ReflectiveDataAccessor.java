package org.mvel3.trait;

import java.beans.Introspector;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ReflectiveDataAccessor implements DataAccessor {

    private final ConcurrentHashMap<Class<?>, Map<String, Method>> getterCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Map<String, Method>> setterCache = new ConcurrentHashMap<>();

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
        return resolveGetters(clazz).get(property);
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
        Map<String, Method> getters = new LinkedHashMap<>();
        if (clazz.isRecord()) {
            for (java.lang.reflect.RecordComponent rc : clazz.getRecordComponents()) {
                Method accessor = rc.getAccessor();
                accessor.trySetAccessible();
                getters.put(rc.getName(), accessor);
            }
        }
        // Bean-style getters, then bare-name accessors (record-style name() on a
        // regular class), matching RoutingTable.hasGetter(). Earlier entries win,
        // so a record component or getName() takes precedence over name().
        for (Method m : clazz.getMethods()) {
            if (m.getParameterCount() != 0 || m.getReturnType() == void.class) {continue;}
            if (m.getDeclaringClass() == Object.class) {continue;}
            String name = m.getName();
            if (name.startsWith("get") && name.length() > 3) {
                m.trySetAccessible();
                getters.putIfAbsent(Introspector.decapitalize(name.substring(3)), m);
            } else if (name.startsWith("is") && name.length() > 2
                       && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {
                m.trySetAccessible();
                getters.putIfAbsent(Introspector.decapitalize(name.substring(2)), m);
            }
        }
        for (Method m : clazz.getMethods()) {
            if (m.getParameterCount() != 0 || m.getReturnType() == void.class) {continue;}
            if (m.getDeclaringClass() == Object.class) {continue;}
            String name = m.getName();
            if (name.equals("toString") || name.equals("hashCode") || name.equals("clone")) {continue;}
            if ((name.startsWith("get") || name.startsWith("set")) && name.length() > 3) {continue;}
            if (name.startsWith("is") && name.length() > 2
                    && (m.getReturnType() == boolean.class || m.getReturnType() == Boolean.class)) {continue;}
            m.trySetAccessible();
            getters.putIfAbsent(name, m);
        }
        return getters;
    }

    private Map<String, Method> buildSetterMap(Class<?> clazz) {
        Map<String, Method> setters = new LinkedHashMap<>();
        for (Method m : clazz.getMethods()) {
            String name = m.getName();
            if (name.startsWith("set") && name.length() > 3 && m.getParameterCount() == 1) {
                setters.put(Introspector.decapitalize(name.substring(3)), m);
            }
        }
        return setters;
    }
}
