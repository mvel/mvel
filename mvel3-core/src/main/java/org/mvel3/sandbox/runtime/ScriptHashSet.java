package org.mvel3.sandbox.runtime;

/** What a script gets for {@link java.util.HashSet}. It keeps the order in which elements were added. */
class ScriptHashSet<E> extends KeySet<E> {

    ScriptHashSet(Values values) {
        super(new ScriptHashMap<>(values));
    }

    @Override
    public boolean add(E element) {
        map.checkChange();
        if (map.lookUp(element) != null) {return false;}
        map.insert(element, map.lastPlace, Boolean.TRUE);
        return true;
    }
}
