package org.mvel3.trait;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class SubjectKeyedMapDataAccessor implements DataAccessor {

    private final Map<Object, Map<String, Object>> store;

    public SubjectKeyedMapDataAccessor(Map<Object, Map<String, Object>> store) {
        this.store = store;
    }

    @Override
    public Object get(Object target, String property) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null ? subjectMap.get(property) : null;
    }

    @Override
    public void set(Object target, String property, Object value) {
        store.computeIfAbsent(target, k -> new HashMap<>()).put(property, value);
    }

    @Override
    public boolean has(Object target, String property) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null && subjectMap.containsKey(property);
    }

    @Override
    public Set<String> propertyNames(Object target) {
        Map<String, Object> subjectMap = store.get(target);
        return subjectMap != null ? subjectMap.keySet() : Set.of();
    }
}
