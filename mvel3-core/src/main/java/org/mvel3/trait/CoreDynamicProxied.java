package org.mvel3.trait;

public interface CoreDynamicProxied extends TraitProxied {

    Object traitCore();

    Object traitDynamicStore();

    @Override
    default Object traitTarget() {
        return traitCore();
    }
}
