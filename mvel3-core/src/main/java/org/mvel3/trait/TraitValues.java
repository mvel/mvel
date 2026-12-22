package org.mvel3.trait;

/**
 * Shared conversion of raw property values to what a trait accessor should return:
 * nested trait proxying and primitive/number coercion. Used by both the JDK proxy
 * handlers and generated (e.g. ByteBuddy) proxies.
 */
public final class TraitValues {

    private TraitValues() {
    }

    public static Object coerce(Object value, Class<?> targetType) {
        if (value == null || targetType.isInstance(value)) return value;

        if (value instanceof Number num) {
            if (targetType == int.class || targetType == Integer.class) return num.intValue();
            if (targetType == long.class || targetType == Long.class) return num.longValue();
            if (targetType == double.class || targetType == Double.class) return num.doubleValue();
            if (targetType == float.class || targetType == Float.class) return num.floatValue();
            if (targetType == short.class || targetType == Short.class) return num.shortValue();
            if (targetType == byte.class || targetType == Byte.class) return num.byteValue();
        }

        if (targetType == boolean.class || targetType == Boolean.class) {
            if (value instanceof Boolean b) return b;
            if (value instanceof String s) return Boolean.parseBoolean(s);
        }

        if (targetType == String.class) return value.toString();

        return value;
    }

    public static Object coerceOrProxy(MetaModel metaModel, TypeDescriptor typeDescriptor, Object value,
                                       Class<?> returnType, String propName) {
        if (value == null) {return null;}
        PropertyDescriptor pd = typeDescriptor.properties().get(propName);
        if (pd == null) {pd = metaModel.findProperty(typeDescriptor.name(), propName);}
        if (pd != null) {
            TypeDescriptor nestedType = metaModel.getType(pd.typeName());
            if (nestedType != null) {
                if ((pd.cardinality() == Cardinality.LIST || pd.cardinality() == Cardinality.SET) && value instanceof Iterable<?> iterable) {
                    java.util.List<Object> proxied = new java.util.ArrayList<>();
                    for (Object element : iterable) {
                        if (metaModel.findAccessor(element) != null) {
                            proxied.add(TraitProxy.create(metaModel, pd.typeName(), element));
                        } else {
                            proxied.add(element);
                        }
                    }
                    if (pd.cardinality() == Cardinality.SET) {
                        return java.util.Collections.unmodifiableSet(new java.util.LinkedHashSet<>(proxied));
                    }
                    return java.util.Collections.unmodifiableList(proxied);
                }
                if (metaModel.findAccessor(value) != null) {
                    return TraitProxy.create(metaModel, pd.typeName(), value);
                }
            }
        }
        return coerce(value, returnType);
    }
}
