package org.mvel3.interpreter;

public class InterpreterException extends RuntimeException {

    private final int line;
    private final int column;
    private final String expression;
    private final String subExpression;

    public InterpreterException(String message, int line, int column,
                                String expression, String subExpression,
                                Throwable cause) {
        super(formatMessage(message, line, column, expression), cause);
        this.line = line;
        this.column = column;
        this.expression = expression;
        this.subExpression = subExpression;
    }

    private static String formatMessage(String message, int line, int column, String expression) {
        return String.format("%s\n  at line %d, column %d in expression: %s", message, line, column, expression);
    }

    public int getLine() { return line; }
    public int getColumn() { return column; }
    public String getExpression() { return expression; }
    public String getSubExpression() { return subExpression; }
}
