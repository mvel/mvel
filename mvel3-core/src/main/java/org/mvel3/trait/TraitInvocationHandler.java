package org.mvel3.trait;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.Map;

class TraitInvocationHandler implements InvocationHandler {

    private final MetaModel metaModel;
    private final TypeDescriptor typeDescriptor;
    private final DataAccessor accessor;
    private final Object target;

    TraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor, DataAccessor accessor, Object target) {
        this.metaModel = metaModel;
        this.typeDescriptor = typeDescriptor;
        this.accessor = accessor;
        this.target = target;
    }

    Object target() {
        return target;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();

        if ("traitTarget".equals(methodName) && method.getParameterCount() == 0) {
            return target;
        }

        if ("toString".equals(methodName) && method.getParameterCount() == 0) {
            return typeDescriptor.name() + "@" + Integer.toHexString(System.identityHashCode(target));
        }

        if ("equals".equals(methodName) && method.getParameterCount() == 1) {
            Object other = args[0];
            if (other == null) {return false;}
            if (java.lang.reflect.Proxy.isProxyClass(other.getClass())) {
                InvocationHandler h = java.lang.reflect.Proxy.getInvocationHandler(other);
                if (h instanceof TraitInvocationHandler tih) {
                    return typeDescriptor.name().equals(tih.typeDescriptor.name())
                           && target.equals(tih.target);
                }
            }
            return false;
        }

        if ("hashCode".equals(methodName) && method.getParameterCount() == 0) {
            return typeDescriptor.name().hashCode() * 31 + target.hashCode();
        }

        if (method.isDefault()) {
            return InvocationHandler.invokeDefault(proxy, method, args);
        }

        String propName = resolvePropertyName(method);

        if (method.getParameterCount() == 1 && methodName.startsWith("set")) {
            accessor.set(target, propName, args[0]);
            return null;
        }

        boolean hasValue = accessor.has(target, propName);
        if (!hasValue) {
            PropertyDescriptor pd = typeDescriptor.properties().get(propName);
            if (pd == null) {pd = metaModel.findProperty(typeDescriptor.name(), propName);}
            if (pd != null && pd.required()) {
                throw new TraitPropertyException(propName, typeDescriptor.name(), target);
            }
            return defaultValue(method.getReturnType());
        }

        Object value = accessor.get(target, propName);

        if (value != null) {
            PropertyDescriptor pd = typeDescriptor.properties().get(propName);
            if (pd == null) {
                pd = metaModel.findProperty(typeDescriptor.name(), propName);
            }
            if (pd != null) {
                TypeDescriptor nestedType = metaModel.getType(pd.typeName());
                if (nestedType != null && value instanceof Map) {
                    return TraitProxy.create(metaModel, pd.typeName(), value);
                }
            }
            value = coerce(value, method.getReturnType());
        }

        return value;
    }

    private String resolvePropertyName(Method method) {
        String name = method.getName();
        if (name.startsWith("get") && name.length() > 3) {
            return java.beans.Introspector.decapitalize(name.substring(3));
        }
        if (name.startsWith("is") && name.length() > 2
                && (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class)) {
            return java.beans.Introspector.decapitalize(name.substring(2));
        }
        if (name.startsWith("set") && name.length() > 3) {
            return java.beans.Introspector.decapitalize(name.substring(3));
        }
        return name;
    }

    private Object coerce(Object value, Class<?> targetType) {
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

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {return null;}
        if (type == boolean.class) {return false;}
        if (type == int.class) {return 0;}
        if (type == long.class) {return 0L;}
        if (type == double.class) {return 0.0;}
        if (type == float.class) {return 0.0f;}
        if (type == short.class) {return (short) 0;}
        if (type == byte.class) {return (byte) 0;}
        if (type == char.class) {return '\0';}
        return null;
    }

}
