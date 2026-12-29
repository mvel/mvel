package org.mvel3.sandbox.runtime;

/** What a script gets for {@link java.util.LinkedHashMap}. A class of its own only for {@code instanceof} and casts. */
final class ScriptLinkedHashMap<K, V> extends ScriptHashMap<K, V> {

    ScriptLinkedHashMap(Values values) {
        super(values);
    }
}
