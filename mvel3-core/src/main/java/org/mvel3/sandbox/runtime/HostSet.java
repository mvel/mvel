package org.mvel3.sandbox.runtime;

import java.util.Collection;
import java.util.Set;

/** A set of the host, for reading, and if the policy allows it, for changing. */
final class HostSet<E> extends KeySet<E> implements HostView {

    private final HostTable<Object, Object> table;

    /** @param reading the view of the same set for reading, if this one is for changing; else null */
    HostSet(Boundary boundary, Set<Object> host, HostSet<?> reading) {
        this(new HostTable.OfSet<>(boundary, host, reading == null ? null : reading.table));
    }

    private HostSet(HostTable<E, ?> table) {
        super(table);
        this.table = ScriptMap.cast(table);
    }

    @Override
    public Object host() {
        return table.host();
    }

    @Override
    public boolean isForChanging() {
        return table.isForChanging();
    }

    @Override
    public boolean add(E element) {
        table.checkChange();
        if (table.lookUp(element) != null) {return false;}
        table.insert(element, table.lastPlace, Boolean.TRUE);
        return true;
    }

    @Override
    public boolean addAll(Collection<? extends E> c) {
        meter.step();
        table.checkChange();
        Object[] elements = known(c).elements();
        return table.insertAll(elements, new Object[elements.length]);
    }
}
