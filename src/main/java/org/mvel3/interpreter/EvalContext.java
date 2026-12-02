package org.mvel3.interpreter;

import java.util.List;
import java.util.Map;

public class EvalContext {

    private final Map<String, Object>    variables;
    private final List<PropertyResolver> resolvers;
    private final EvalContext            parent;

    public EvalContext(Map<String, Object> variables) {
        this(variables, List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()));
    }

    public EvalContext(Map<String, Object> variables, List<PropertyResolver> resolvers) {
        this.variables = variables;
        this.resolvers = resolvers;
        this.parent    = null;
    }

    public EvalContext(EvalContext parent) {
        this.variables = new java.util.HashMap<>();
        this.resolvers = parent.resolvers;
        this.parent    = parent;
    }

    public Object getVariable(String name) {
        if (variables.containsKey(name)) {
            return variables.get(name);
        }
        if (parent != null) {
            return parent.getVariable(name);
        }
        return null;
    }

    public boolean hasVariable(String name) {
        if (variables.containsKey(name)) {
            return true;
        }
        return parent != null && parent.hasVariable(name);
    }

    public void setVariable(String name, Object value) {
        variables.put(name, value);
    }

    public Map<String, Object> getVariables() {
        return variables;
    }

    public List<PropertyResolver> getResolvers() {
        return resolvers;
    }
}
