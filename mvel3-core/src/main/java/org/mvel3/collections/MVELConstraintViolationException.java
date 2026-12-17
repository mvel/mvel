package org.mvel3.collections;

import org.mvel3.MVELException;

public class MVELConstraintViolationException extends MVELException {

    public MVELConstraintViolationException(String message, String expression, int line, int column) {
        super(message, expression, line, column);
    }
}
