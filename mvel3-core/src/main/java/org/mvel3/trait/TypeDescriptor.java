package org.mvel3.trait;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record TypeDescriptor(String name, Class<?> javaType, Map<String, PropertyDescriptor> properties, List<String> supertypes) {

    public TypeDescriptor {
        properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
        supertypes = List.copyOf(supertypes);
    }
}
