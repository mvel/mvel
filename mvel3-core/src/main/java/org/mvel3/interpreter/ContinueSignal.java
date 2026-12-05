package org.mvel3.interpreter;

public class ContinueSignal extends RuntimeException {

    public ContinueSignal() {
        super(null, null, true, false);
    }
}
