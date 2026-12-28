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
        this(target, target.getClass(), methodName);
    }

    /** @param type the type of the object that has the methods, which is its class or the declared type */
    InterpretedMethodReference(Object target, Class<?> type, String methodName) {
        this.kind = Kind.BOUND;
        this.target = target;
        this.targetType = type;
        this.methodName = methodName;
    }

    public InterpretedMethodReference(Class<?> targetType, String methodName) {
        this.kind = Kind.UNBOUND;
        this.target = null;
        this.targetType = targetType;
        this.methodName = methodName;
    }

    private EvalContext scope;

    /** Sets where the reference is written, for the constructor of a class that the script declares. */
    InterpretedMethodReference in(EvalContext scope) {
        this.scope = scope;
        return this;
    }

    Object[] withCode(Object[] args) {
        return InterpretedObject.class.isAssignableFrom(targetType) && scope != null
               ? InterpretedClass.withCode(targetType, args, null, scope) : args;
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
