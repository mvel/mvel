package org.mvel3.trait;

public interface SchemaAdapter<S> {

    TypeDescriptor fromSource(S source, String fqn);
}
