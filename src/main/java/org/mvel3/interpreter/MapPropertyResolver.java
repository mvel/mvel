package org.mvel3.interpreter;

import java.util.Map;

public class MapPropertyResolver implements PropertyResolver {

    @Override
    public boolean canResolve(Object target, String name) {
        return target instanceof Map<?, ?> map && map.containsKey(name);
    }

    @Override
    public Object resolve(Object target, String name) {
        return ((Map<?, ?>) target).get(name);
    }
}
