package org.mvel3.interpreter;

public class BreakSignal extends RuntimeException {

    private final String label;

    /**
     * @param label the label of the statement that is meant, or null for the innermost one
     */
    public BreakSignal(String label) {
        super(null, null, true, false);
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
