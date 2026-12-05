package org.mvel3.interpreter;

public class BreakSignal extends RuntimeException {

    public BreakSignal() {
        super(null, null, true, false);
    }
}
