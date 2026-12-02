package org.mvel3.interpreter;

public class ReturnValue extends RuntimeException {

    private final Object value;

    public ReturnValue(Object value) {
        super(null, null, true, false);
        this.value = value;
    }

    public Object getValue() {
        return value;
    }
}
