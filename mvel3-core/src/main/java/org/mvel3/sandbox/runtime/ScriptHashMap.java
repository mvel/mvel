package org.mvel3.sandbox.runtime;

/** What a script gets for {@link java.util.HashMap}. It keeps the order in which keys were added. A capacity that a script gives is not needed. */
class ScriptHashMap<K, V> extends TableMap<K, V> {

    ScriptHashMap(Values values) {
        super(values);
    }
}
