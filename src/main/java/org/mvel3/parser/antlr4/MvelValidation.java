package org.mvel3.parser.antlr4;

import org.mvel3.MVELParseException;

public final class MvelValidation {

    private MvelValidation() {}

    public static void validateNotEmpty(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new MVELParseException("Empty or blank expression",
                    expression != null ? expression : "", 0, 0);
        }
    }
}
