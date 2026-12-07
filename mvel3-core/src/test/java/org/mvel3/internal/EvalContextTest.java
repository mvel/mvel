package org.mvel3.internal;

import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.EvalContext;
import org.mvel3.interpreter.InterpreterException;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EvalContextTest {

    @Test
    void interpreterExceptionCapturesSourceLocation() {
        var ex = new InterpreterException("Cannot access property 'name' on null",
                                          1, 7, "person.name", "person", null);
        assertThat(ex.getMessage()).contains("line 1, column 7");
        assertThat(ex.getMessage()).contains("person.name");
        assertThat(ex.getLine()).isEqualTo(1);
        assertThat(ex.getColumn()).isEqualTo(7);
        assertThat(ex.getExpression()).isEqualTo("person.name");
    }

    @Test
    void interpreterExceptionPreservsCause() {
        var cause = new NullPointerException("oops");
        var ex = new InterpreterException("fail", 1, 0, "expr", "expr", cause);
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void evalContextResolvesVariables() {
        Map<String, Object> vars = Map.of("x", 42, "name", "hello");
        var ctx = new EvalContext(vars);
        assertThat(ctx.getVariable("x")).isEqualTo(42);
        assertThat(ctx.getVariable("name")).isEqualTo("hello");
        assertThat(ctx.hasVariable("x")).isTrue();
        assertThat(ctx.hasVariable("missing")).isFalse();
    }

    @Test
    void evalContextReturnsNullForMissingVariable() {
        Map<String, Object> vars = Map.of("x", 42);
        var ctx = new EvalContext(vars);
        assertThat(ctx.getVariable("missing")).isNull();
    }

    @Test
    void setVariableWritesToMap() {
        Map<String, Object> vars = new HashMap<>(Map.of("x", 0));
        var                 ctx  = new EvalContext(vars);
        ctx.setVariable("x", 42);
        assertThat(ctx.getVariable("x")).isEqualTo(42);
        assertThat(vars.get("x")).isEqualTo(42);
    }

    @Test
    void setVariableCreatesNewEntry() {
        Map<String, Object> vars = new HashMap<>();
        var                 ctx  = new EvalContext(vars);
        ctx.setVariable("y", "hello");
        assertThat(ctx.getVariable("y")).isEqualTo("hello");
        assertThat(ctx.hasVariable("y")).isTrue();
    }

    @Test
    void childScopeSeesParentVariables() {
        var parent = new EvalContext(new HashMap<>(Map.of("x", 1)));
        var child  = new EvalContext(parent);
        assertThat(child.getVariable("x")).isEqualTo(1);
        assertThat(child.hasVariable("x")).isTrue();
    }

    @Test
    void childScopeLocalShadowsParent() {
        var parent = new EvalContext(new HashMap<>(Map.of("x", 1)));
        var child  = new EvalContext(parent);
        child.declareVariable("x", 99);
        assertThat(child.getVariable("x")).isEqualTo(99);
        assertThat(parent.getVariable("x")).isEqualTo(1);
    }

    @Test
    void childScopeDoesNotLeakToParent() {
        var parent = new EvalContext(new HashMap<>());
        var child  = new EvalContext(parent);
        child.setVariable("local", "only here");
        assertThat(child.getVariable("local")).isEqualTo("only here");
        assertThat(parent.hasVariable("local")).isFalse();
    }

}
