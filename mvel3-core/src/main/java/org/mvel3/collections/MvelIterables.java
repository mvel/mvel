package org.mvel3.collections;

import java.util.Iterator;

public final class MvelIterables {

    private MvelIterables() {}

    public static <T> MvelIterable<T> requireNonEmpty(
            MvelIterable<T> source, String typeExpr, String varName, int line, int col) {
        return new MvelIterable<>() {
            @Override
            public Iterator<T> iterator() {
                Iterator<T> delegate = source.iterator();
                if (!delegate.hasNext()) {
                    throw new MVELConstraintViolationException(
                            "Non-empty constraint violated: " + typeExpr + " " + varName + " is empty",
                            typeExpr + " " + varName, line, col);
                }
                return delegate;
            }
        };
    }
}
