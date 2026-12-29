package org.mvel3.sandbox.runtime;

import java.util.Set;

/** A set of the host, for reading. */
final class HostSet<E> extends KeySet<E> implements HostView {

    HostSet(Boundary boundary, Set<?> host) {
        super(new HostTable.OfSet<>(boundary, host));
    }

    @Override
    public Object host() {
        return ((HostView) map).host();
    }

    @Override
    public boolean add(E element) {
        throw HostView.readOnly();
    }
}
