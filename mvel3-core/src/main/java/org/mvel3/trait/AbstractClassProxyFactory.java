package org.mvel3.trait;

public interface AbstractClassProxyFactory {

    Object create(MetaModel metaModel, TypeDescriptor type, DataAccessor accessor, Object target);

    default Object create(MetaModel metaModel, TypeDescriptor type, RoutingTable routing,
                          Object core, DataAccessor coreAccessor,
                          Object dynamicStore, DataAccessor dynamicAccessor) {
        throw new UnsupportedOperationException(
            "This factory does not support core+dynamic proxying. "
            + "Override this method to add support.");
    }
}
