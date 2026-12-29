package org.mvel3.sandbox.runtime;

/** A collection or map of the host, as a script sees it: for reading, unless the policy allows more. What is in it goes through the {@link Boundary} on its way out. */
interface HostView {

    /** The collection or map itself. A script never gets it. */
    Object host();

    /** Whether the script may change it. */
    default boolean isForChanging() {
        return false;
    }

    /** Whether it is only a part of a collection of the host. Such a part leaves as a copy. */
    default boolean isPart() {
        return false;
    }

    static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("This collection belongs to the application and can only be read. Make a copy to change it, for example new ArrayList(..)");
    }
}
