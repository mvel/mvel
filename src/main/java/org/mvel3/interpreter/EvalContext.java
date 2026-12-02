package org.mvel3.interpreter;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class EvalContext {

    private final Map<String, Object> variables;
    private final List<PropertyResolver> resolvers;

    public EvalContext(Map<String, Object> variables) {
        this(variables, List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()));
    }

    public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers) {
        this.variables = variables;
        this.resolvers = resolvers;
    }

    public Object getVariable(String name) {
        return variables.get(name);
    }

    public boolean hasVariable(String name) {
        return variables.containsKey(name);
    }

    public Map<String, Object> getVariables() {
        return variables;
    }

    public List<PropertyResolver> getResolvers() {
        return resolvers;
    }
}
