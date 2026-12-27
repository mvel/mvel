package org.mvel3.interpreter;

public class InterpretedMethodReference {

    enum Kind { BOUND, UNBOUND }

    /** The name in a reference to a constructor, <code>Person::new</code>. */
    static final String CONSTRUCTOR = "new";

    private final Kind kind;
    private final Object target;
    private final Class<?> targetType;
    private final String methodName;

    public InterpretedMethodReference(Object target, String methodName) {
        this.kind = Kind.BOUND;
        this.target = target;
        this.targetType = target.getClass();
        this.methodName = methodName;
    }

    public InterpretedMethodReference(Class<?> targetType, String methodName) {
        this.kind = Kind.UNBOUND;
        this.target = null;
        this.targetType = targetType;
        this.methodName = methodName;
    }

    public Kind getKind() {
        return kind;
    }

    public Object getTarget() {
        return target;
    }

    public Class<?> getTargetType() {
        return targetType;
    }

    public String getMethodName() {
        return methodName;
    }
}
