package org.mvel3.test;

import org.mvel3.MVEL;
import org.mvel3.Mode;

import java.util.Map;
import java.util.Set;

public enum ExecutionMode {
    COMPILED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.executeExpression(Mode.COMPILED, expr, imports, vars);
        }
    },
    INTERPRETED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.executeExpression(Mode.INTERPRETED, expr, imports, vars);
        }
    },
    BYTECODE {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.executeExpression(Mode.BYTECODE, expr, imports, vars);
        }
    };

    public abstract Object eval(String expr, Set<String> imports, Map<String, Object> vars);

    public Object eval(String expr, Set<String> imports, Map<String, org.mvel3.Type<?>> types, Map<String, Object> vars) {
        return MVEL.executeExpression(Mode.valueOf(name()), expr, imports, types, org.mvel3.Type.OBJECT, vars);
    }
}
