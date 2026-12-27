package org.mvel3.interpreter;

public class YieldSignal extends RuntimeException {

    private final Object value;

    public YieldSignal(Object value) {
        super(null, null, true, false);
        this.value = value;
    }

    public Object getValue() {
        return value;
    }
}
