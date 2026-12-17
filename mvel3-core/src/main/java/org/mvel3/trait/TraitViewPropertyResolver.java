package org.mvel3.trait;

import org.mvel3.interpreter.PropertyResolver;

public class TraitViewPropertyResolver implements PropertyResolver {

    private final MetaModel metaModel;

    public TraitViewPropertyResolver(MetaModel metaModel) {
        this.metaModel = metaModel;
    }

    @Override
    public boolean canResolve(Object target, String name) {
        if (!(target instanceof TraitView view)) return false;
        return metaModel.findProperty(view.type().name(), name) != null;
    }

    @Override
    public Object resolve(Object target, String name) {
        TraitView view = (TraitView) target;
        PropertyDescriptor pd = metaModel.findProperty(view.type().name(), name);
        if (pd == null) {
            throw new TraitPropertyException(name, view.type().name(), view.target());
        }

        boolean hasValue = view.accessor().has(view.target(), name);

        if (!hasValue) {
            if (pd.required()) {
                throw new TraitPropertyException(name, view.type().name(), view.target());
            }
            return null;
        }

        Object value = view.accessor().get(view.target(), name);

        if (value != null) {
            TypeDescriptor nestedType = metaModel.getType(pd.typeName());
            if (nestedType != null && value instanceof java.util.Map) {
                return TraitProxy.create(metaModel, pd.typeName(), value);
            }
        }

        return value;
    }
}
