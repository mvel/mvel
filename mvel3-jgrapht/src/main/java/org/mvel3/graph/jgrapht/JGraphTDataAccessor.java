package org.mvel3.graph.jgrapht;

import org.jgrapht.Graph;
import org.mvel3.trait.DataAccessor;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class JGraphTDataAccessor implements DataAccessor {

    private final Graph<?, ?> graph;
    private final ConcurrentHashMap<Class<?>, Map<String, PropertyDescriptor>> propertyCache =
            new ConcurrentHashMap<>();

    public JGraphTDataAccessor(Graph<?, ?> graph) {
        this.graph = graph;
    }

    @Override
    public String getTypeName(Object target) {
        return target.getClass().getSimpleName();
    }

    @Override
    public Object get(Object target, String property) {
        PropertyDescriptor pd = findPropertyDescriptor(target, property);
        if (pd != null && pd.getReadMethod() != null) {
            try {
                return pd.getReadMethod().invoke(target);
            } catch (Exception e) {
                return null;
            }
        }
        List<Object> edgeTargets = getEdgeTargets(target, property);
        return edgeTargets.isEmpty() ? null : edgeTargets;
    }

    @Override
    public void set(Object target, String property, Object value) {
        PropertyDescriptor pd = findPropertyDescriptor(target, property);
        if (pd != null && pd.getWriteMethod() != null) {
            try {
                pd.getWriteMethod().invoke(target, value);
            } catch (Exception e) {
                throw new IllegalArgumentException(
                        "Cannot set property '" + property + "' on " + target.getClass().getSimpleName(), e);
            }
        }
    }

    @Override
    public boolean has(Object target, String property) {
        if (findPropertyDescriptor(target, property) != null) return true;
        return !getEdgeTargets(target, property).isEmpty();
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Set<String> names = new LinkedHashSet<>(getPropertyDescriptors(target.getClass()).keySet());
        @SuppressWarnings("unchecked")
        Graph<Object, Object> g = (Graph<Object, Object>) graph;
        if (g.containsVertex(target)) {
            for (Object edge : g.outgoingEdgesOf(target)) {
                names.add(edge.getClass().getSimpleName());
            }
        }
        return names;
    }

    @SuppressWarnings("unchecked")
    private List<Object> getEdgeTargets(Object source, String edgeTypeName) {
        Graph<Object, Object> g = (Graph<Object, Object>) graph;
        if (!g.containsVertex(source)) return List.of();
        List<Object> targets = new ArrayList<>();
        for (Object edge : g.outgoingEdgesOf(source)) {
            if (edge.getClass().getSimpleName().equals(edgeTypeName)) {
                targets.add(g.getEdgeTarget(edge));
            }
        }
        return targets;
    }

    private PropertyDescriptor findPropertyDescriptor(Object target, String property) {
        return getPropertyDescriptors(target.getClass()).get(property);
    }

    private Map<String, PropertyDescriptor> getPropertyDescriptors(Class<?> clazz) {
        return propertyCache.computeIfAbsent(clazz, c -> {
            Map<String, PropertyDescriptor> map = new LinkedHashMap<>();
            try {
                for (PropertyDescriptor pd : Introspector.getBeanInfo(c, Object.class).getPropertyDescriptors()) {
                    map.put(pd.getName(), pd);
                }
            } catch (IntrospectionException e) {
                // return empty map
            }
            return map;
        });
    }
}
