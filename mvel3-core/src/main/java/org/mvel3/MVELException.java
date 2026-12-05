package org.mvel3;

public class MVELException extends RuntimeException {

    private final String expression;
    private final int line;
    private final int column;

    public MVELException(String message, String expression, int line, int column) {
        super(formatMessage(message, expression, line, column));
        this.expression = expression;
        this.line = line;
        this.column = column;
    }

    public MVELException(String message, String expression, int line, int column, Throwable cause) {
        super(formatMessage(message, expression, line, column), cause);
        this.expression = expression;
        this.line = line;
        this.column = column;
    }

    private static String formatMessage(String message, String expression, int line, int column) {
        if (expression == null || expression.isEmpty()) {
            return message;
        }
        return String.format("%s\n  at line %d, column %d in expression: %s", message, line, column, expression);
    }

    public String getExpression() { return expression; }
    public int getLine() { return line; }
    public int getColumn() { return column; }
}
