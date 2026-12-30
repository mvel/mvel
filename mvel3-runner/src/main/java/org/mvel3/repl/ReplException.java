package org.mvel3.repl;

public class ReplException extends RuntimeException {

    private final String input;

    public ReplException(String message, String input, Throwable cause) {
        super(message, cause);
        this.input = input;
    }

    public String getInput() {
        return input;
    }
}
