package org.mvel3.trait;

public record TraitView(Object target, TypeDescriptor type, DataAccessor accessor) {

    public Object get(String property) {
        PropertyDescriptor pd = type.properties().get(property);
        if (pd != null && pd.required() && !accessor.has(target, property)) {
            throw new TraitPropertyException(property, type.name(), target);
        }
        return accessor.get(target, property);
    }

    public void set(String property, Object value) {
        accessor.set(target, property, value);
    }
}
