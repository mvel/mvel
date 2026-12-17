package org.mvel3.trait;

import java.util.AbstractList;
import java.util.List;

public class ProxiedList<T> extends AbstractList<T> {

    private final List<Object> backing;
    private final MetaModel metaModel;
    private final String typeName;

    public ProxiedList(List<Object> backing, MetaModel metaModel, String typeName) {
        this.backing = backing;
        this.metaModel = metaModel;
        this.typeName = typeName;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(int index) {
        Object element = backing.get(index);
        if (element == null) return null;
        if (element instanceof CoreDynamicProxied cdp) {
            return (T) TraitProxy.create(metaModel, typeName,
                cdp.traitCore(), cdp.traitDynamicStore());
        }
        return (T) TraitProxy.create(metaModel, typeName, element);
    }

    @Override
    @SuppressWarnings("unchecked")
    public T set(int index, Object element) {
        Object previous = backing.set(index, element);
        if (previous == null) return null;
        return (T) TraitProxy.create(metaModel, typeName, previous);
    }

    @Override
    public int size() {
        return backing.size();
    }

    public List<Object> unwrap() {
        return backing;
    }
}
