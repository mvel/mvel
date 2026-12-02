package org.mvel3.interpreter;

public interface PropertyResolver {
    boolean canResolve(Object target, String name);
    Object resolve(Object target, String name);
}
