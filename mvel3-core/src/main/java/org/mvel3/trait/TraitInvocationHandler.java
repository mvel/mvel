package org.mvel3.trait;

import java.lang.reflect.Method;

class TraitInvocationHandler extends AbstractTraitInvocationHandler {

    private final DataAccessor accessor;
    private final Object target;

    TraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor,
                           DataAccessor accessor, Object target) {
        super(metaModel, typeDescriptor);
        this.accessor = accessor;
        this.target = target;
    }

    @Override
    Object target() {
        return target;
    }

    @Override
    protected Object dispatchGet(Object proxy, Method method, String propName) {
        boolean hasValue = accessor.has(target, propName);
        if (!hasValue) {
            PropertyDescriptor pd = typeDescriptor.properties().get(propName);
            if (pd == null) pd = metaModel.findProperty(typeDescriptor.name(), propName);
            if (pd != null && pd.required()) {
                throw new TraitPropertyException(propName, typeDescriptor.name(), target);
            }
            return defaultValue(method.getReturnType());
        }

        Object value = accessor.get(target, propName);
        return coerceOrProxy(value, method, propName);
    }

    @Override
    protected void dispatchSet(Object proxy, Method method, String propName, Object value) {
        accessor.set(target, propName, value);
    }
}
