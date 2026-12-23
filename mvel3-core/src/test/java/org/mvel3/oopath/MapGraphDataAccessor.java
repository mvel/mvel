package org.mvel3.oopath;

import org.mvel3.trait.DataAccessor;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

class MapGraphDataAccessor implements DataAccessor {

    @Override
    public String getTypeName(Object target) {
        if (target instanceof Map<?, ?> m) {
            Object type = m.get("__type");
            return type != null ? type.toString() : null;
        }
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object get(Object target, String property) {
        return target instanceof Map<?, ?> m ? m.get(property) : null;
    }

    @Override
    public boolean has(Object target, String property) {
        return target instanceof Map<?, ?> m && m.containsKey(property);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Set<String> propertyNames(Object target) {
        return target instanceof Map<?, ?> m
                ? new LinkedHashSet<>((Set<String>) (Set<?>) m.keySet())
                : Set.of();
    }

    @Override
    public void set(Object target, String property, Object value) {
        throw new UnsupportedOperationException();
    }
}
