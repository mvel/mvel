package org.mvel3.sandbox.runtime;

/** Something that holds other values. {@link Values} calls these, one level of depth further down. */
interface ScriptValue {

    /** What it was made in. Outside of that it is of no use. */
    Values session();

    boolean equalTo(Object other);

    int hash();

    void print(Text out);
}
