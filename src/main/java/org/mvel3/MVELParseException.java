package org.mvel3;

public class MVELParseException extends MVELException {

    public MVELParseException(String message, String expression, int line, int column) {
        super(message, expression, line, column);
    }

    public MVELParseException(String message, String expression, int line, int column, Throwable cause) {
        super(message, expression, line, column, cause);
    }
}
