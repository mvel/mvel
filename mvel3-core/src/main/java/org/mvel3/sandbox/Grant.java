package org.mvel3.sandbox;

import java.util.List;

/** One line of a policy as its author wrote it. The member is looked up when the policy is built. */
record Grant(Op op, String name, String javaName, List<Class<?>> parameterTypes) {

    enum Op {READ, READ_MUTABLE, WRITE, CALL, CONSTRUCT, CONSTANT, IMPLEMENT}

    Grant {
        parameterTypes = List.copyOf(parameterTypes);
    }
}
