package org.mvel3.trait;

import java.util.Map;
import java.util.Set;

public class MapDataAccessor implements DataAccessor {

    @Override
    @SuppressWarnings("unchecked")
    public Object get(Object target, String property) {
        return ((Map<String, Object>) target).get(property);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void set(Object target, String property, Object value) {
        ((Map<String, Object>) target).put(property, value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean has(Object target, String property) {
        return ((Map<String, Object>) target).containsKey(property);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Set<String> propertyNames(Object target) {
        return ((Map<String, Object>) target).keySet();
    }
}
