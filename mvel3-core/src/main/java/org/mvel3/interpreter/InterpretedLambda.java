package org.mvel3.interpreter;

import org.antlr.v4.runtime.tree.ParseTree;

import java.util.List;

public class InterpretedLambda {

    private final List<String> parameterNames;
    private final ParseTree body;
    private final EvalContext capturedScope;
    private final String expression;

    public InterpretedLambda(List<String> parameterNames, ParseTree body,
                             EvalContext capturedScope, String expression) {
        this.parameterNames = parameterNames;
        this.body = body;
        this.capturedScope = capturedScope;
        this.expression = expression;
    }

    public Object invoke(Mvel3InterpreterVisitor visitor, Object... args) {
        return invoke(visitor, new Class<?>[0], args);
    }

    Object invoke(Mvel3InterpreterVisitor visitor, Class<?>[] parameterTypes, Object[] args) {
        EvalContext childScope = new EvalContext(capturedScope);
        for (int i = 0; i < parameterNames.size() && i < args.length; i++) {
            childScope.declareVariable(parameterNames.get(i), args[i]);
            if (args[i] != null) {
                childScope.setStaticType(parameterNames.get(i), i < parameterTypes.length && parameterTypes[i].isPrimitive()
                                                                ? parameterTypes[i] : args[i].getClass());
            }
        }
        try {
            return visitor.evaluate(body, childScope);
        } catch (ReturnValue rv) {
            return rv.getValue();
        }
    }

    public List<String> getParameterNames() {
        return parameterNames;
    }

    public int getArity() {
        return parameterNames.size();
    }
}