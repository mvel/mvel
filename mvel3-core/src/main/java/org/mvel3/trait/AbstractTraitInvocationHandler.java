package org.mvel3.trait;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

abstract class AbstractTraitInvocationHandler implements InvocationHandler {

    protected final MetaModel metaModel;
    protected final TypeDescriptor typeDescriptor;

    protected AbstractTraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor) {
        this.metaModel = metaModel;
        this.typeDescriptor = typeDescriptor;
    }

    abstract Object target();

    protected abstract Object dispatchGet(Object proxy, Method method, String propName) throws Throwable;

    protected abstract void dispatchSet(Object proxy, Method method, String propName, Object value) throws Throwable;

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String methodName = method.getName();

        if ("traitTarget".equals(methodName) && method.getParameterCount() == 0) {
            return target();
        }
        if ("traitCore".equals(methodName) && method.getParameterCount() == 0
                && this instanceof CoreTraitInvocationHandler cth) {
            return cth.target();
        }
        if ("traitDynamicStore".equals(methodName) && method.getParameterCount() == 0
                && this instanceof CoreTraitInvocationHandler cth) {
            return cth.dynamicStore();
        }
        if ("toString".equals(methodName) && method.getParameterCount() == 0) {
            return typeDescriptor.name() + "@" + Integer.toHexString(System.identityHashCode(target()));
        }
        if ("equals".equals(methodName) && method.getParameterCount() == 1) {
            return handleEquals(args[0]);
        }
        if ("hashCode".equals(methodName) && method.getParameterCount() == 0) {
            return handleHashCode();
        }
        if (method.isDefault()) {
            return InvocationHandler.invokeDefault(proxy, method, args);
        }

        String propName = resolvePropertyName(method);

        if (method.getParameterCount() == 1 && methodName.startsWith("set")) {
            dispatchSet(proxy, method, propName, args[0]);
            return null;
        }

        return dispatchGet(proxy, method, propName);
    }

    protected boolean handleEquals(Object other) {
        if (other == null) return false;
        if (Proxy.isProxyClass(other.getClass())) {
            InvocationHandler h = Proxy.getInvocationHandler(other);
            if (h instanceof AbstractTraitInvocationHandler ath) {
                return typeDescriptor.name().equals(ath.typeDescriptor.name())
                       && target().equals(ath.target());
            }
        }
        return false;
    }

    protected int handleHashCode() {
        return typeDescriptor.name().hashCode() * 31 + target().hashCode();
    }

    protected String resolvePropertyName(Method method) {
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

    protected static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0.0;
        if (type == float.class) return 0.0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return '\0';
        return null;
    }

    protected Object coerceOrProxy(Object value, Method method, String propName) {
        return TraitValues.coerceOrProxy(metaModel, typeDescriptor, value, method.getReturnType(), propName);
    }
}
