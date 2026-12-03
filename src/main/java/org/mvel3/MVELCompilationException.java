package org.mvel3;

public class MVELCompilationException extends MVELException {

    private final String javacErrors;

    public MVELCompilationException(String message, String expression, int line, int column, String javacErrors) {
        super(message, expression, line, column);
        this.javacErrors = javacErrors;
    }

    public MVELCompilationException(String message, String expression, int line, int column, String javacErrors, Throwable cause) {
        super(message, expression, line, column, cause);
        this.javacErrors = javacErrors;
    }

    public String getJavacErrors() { return javacErrors; }
}
