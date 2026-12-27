package org.mvel3.interpreter;

public class ContinueSignal extends RuntimeException {

    private final String label;

    /**
     * @param label the label of the statement that is meant, or null for the innermost one
     */
    public ContinueSignal(String label) {
        super(null, null, true, false);
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
