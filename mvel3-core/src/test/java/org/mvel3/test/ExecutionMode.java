package org.mvel3.test;

import org.mvel3.MVEL;

import java.util.Map;
import java.util.Set;

public enum ExecutionMode {
    COMPILED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.COMPILED.executeExpression(expr, imports, vars);
        }
    },
    INTERPRETED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.INTERPRETED.executeExpression(expr, imports, vars);
        }
    };

    public abstract Object eval(String expr, Set<String> imports, Map<String, Object> vars);
}
