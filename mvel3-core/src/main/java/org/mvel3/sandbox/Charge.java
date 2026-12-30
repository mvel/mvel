package org.mvel3.sandbox;

import java.util.Locale;

/** What a call of a member costs a script. The words are those of {@code values.txt}. */
public enum Charge {
    /** One step: the work is small whatever the arguments. */
    DIRECT,
    /** The same, but it can take up to two microseconds: two steps. */
    SLOW,
    /** The length of the text or array that is read, and of the result. */
    LENGTH,
    /** The length of one text times that of the other. */
    SEARCH,
    /** The digits of the numbers, or their square. */
    NUMBER,
    /** The memory that is allocated. */
    ALLOC,
    /** Each element that is touched. */
    ELEMENTS,
    /** Each element at each stage of a stream. */
    STREAM,
    /** Each call of a function. */
    FUNCTION,
    /** A member of the host. */
    HOST;

    String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
