package org.mvel3.trait;

import java.lang.reflect.Method;

class CoreTraitInvocationHandler extends AbstractTraitInvocationHandler {

    private final RoutingTable routing;
    private final Object core;
    private final DataAccessor coreAccessor;
    private final Object dynamicStore;
    private final DataAccessor dynamicAccessor;

    CoreTraitInvocationHandler(MetaModel metaModel, TypeDescriptor typeDescriptor,
                                RoutingTable routing,
                                Object core, DataAccessor coreAccessor,
                                Object dynamicStore, DataAccessor dynamicAccessor) {
        super(metaModel, typeDescriptor);
        this.routing = routing;
        this.core = core;
        this.coreAccessor = coreAccessor;
        this.dynamicStore = dynamicStore;
        this.dynamicAccessor = dynamicAccessor;
    }

    @Override
    Object target() {
        return core;
    }

    Object dynamicStore() {
        return dynamicStore;
    }

    @Override
    protected Object dispatchGet(Object proxy, Method method, String propName) throws Throwable {
        int ordinal = routing.getOrdinal(method);
        if (ordinal < 0) {
            throw new TraitPropertyException(propName, typeDescriptor.name(), core);
        }

        if (routing.isCore(ordinal)) {
            Object value = coreAccessor.get(core, propName);
            if (value == null) {
                PropertyDescriptor pd = metaModel.findProperty(typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName, typeDescriptor.name(), core);
                }
            }
            return coerceOrProxy(value, method, propName);
        } else {
            if (!dynamicAccessor.has(dynamicStore, propName)) {
                PropertyDescriptor pd = metaModel.findProperty(typeDescriptor.name(), propName);
                if (pd != null && pd.required()) {
                    throw new TraitPropertyException(propName, typeDescriptor.name(), dynamicStore);
                }
                return defaultValue(method.getReturnType());
            }
            Object value = dynamicAccessor.get(dynamicStore, propName);
            return coerceOrProxy(value, method, propName);
        }
    }

    @Override
    protected void dispatchSet(Object proxy, Method method, String propName, Object value) throws Throwable {
        int ordinal = routing.getOrdinal(method);
        if (ordinal < 0) {
            throw new TraitPropertyException(propName, typeDescriptor.name(), core);
        }
        if (routing.isCore(ordinal)) {
            coreAccessor.set(core, propName, value);
        } else {
            dynamicAccessor.set(dynamicStore, propName, value);
        }
    }
}
