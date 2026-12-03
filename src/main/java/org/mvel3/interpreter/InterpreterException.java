package org.mvel3.interpreter;

import org.mvel3.MVELException;

public class InterpreterException extends MVELException {

    private final String subExpression;

    public InterpreterException(String message, int line, int column,
                                String expression, String subExpression,
                                Throwable cause) {
        super(message, expression, line, column, cause);
        this.subExpression = subExpression;
    }

    public String getSubExpression() { return subExpression; }
}
