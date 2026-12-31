package org.mvel3.eventmatcher.alpha;

import java.util.Set;

public interface AlphaNode<R> {
    Set<R> evaluate(Object value);

    R getRule();

    boolean test(Object value);
}
