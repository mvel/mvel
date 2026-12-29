package org.mvel3.sandbox.runtime;

/** A collection or map of the host, as a script sees it: for reading only. What is in it goes through the {@link Boundary} on its way out. */
interface HostView {

    /** The collection or map itself. A script never gets it. */
    Object host();

    static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("This collection belongs to the application and can only be read. Make a copy to change it, for example new ArrayList(..)");
    }
}
