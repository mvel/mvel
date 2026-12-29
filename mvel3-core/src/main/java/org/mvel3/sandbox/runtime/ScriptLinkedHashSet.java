package org.mvel3.sandbox.runtime;

/** What a script gets for {@link java.util.LinkedHashSet}. A class of its own only for {@code instanceof} and casts. */
final class ScriptLinkedHashSet<E> extends ScriptHashSet<E> {

    ScriptLinkedHashSet(Values values) {
        super(values);
    }
}
