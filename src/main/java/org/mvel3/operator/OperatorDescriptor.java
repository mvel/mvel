package org.mvel3.operator;

import java.lang.reflect.Method;

public record OperatorDescriptor(String name,
                                 Class<?> declaringClass,
                                 Method method,
                                 int leftParamIndex,
                                 int rightParamIndex,
                                 int[] argParamIndices,
                                 int[] constructorArgIndices,
                                 boolean isStatic,
                                 Lifecycle lifecycle,
                                 boolean imperfect) {

    public String methodName() {
        return method.getName();
    }

    public int totalParams() {
        return method.getParameterCount();
    }

    public boolean isInstance() {
        return !isStatic;
    }

    public int totalConstructorParams() {
        return constructorArgIndices.length;
    }
}
