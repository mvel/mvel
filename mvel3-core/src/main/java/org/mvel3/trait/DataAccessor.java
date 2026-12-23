package org.mvel3.trait;

import java.util.Set;

public interface DataAccessor {

    Object get(Object target, String property);

    void set(Object target, String property, Object value);

    boolean has(Object target, String property);

    Set<String> propertyNames(Object target);

    default String getTypeName(Object target) {
        return null;
    }

}
