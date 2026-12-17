package org.mvel3.trait;

public interface AbstractClassProxyFactory {

    Object create(MetaModel metaModel, TypeDescriptor type, DataAccessor accessor, Object target);
}
