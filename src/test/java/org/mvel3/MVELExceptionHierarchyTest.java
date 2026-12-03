package org.mvel3;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.interpreter.InterpreterException;
import org.mvel3.parser.MvelParser;
import org.mvel3.transpiler.MVELTranspilerException;

import java.util.Map;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MVELExceptionHierarchyTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @Test
    void mvelExceptionCarriesExpressionAndPosition() {
        MVELException ex = new MVELException("test error", "x + y", 1, 5);
        assertThat(ex).isInstanceOf(RuntimeException.class);
        assertThat(ex.getMessage()).contains("test error");
        assertThat(ex.getExpression()).isEqualTo("x + y");
        assertThat(ex.getLine()).isEqualTo(1);
        assertThat(ex.getColumn()).isEqualTo(5);
    }

    @Test
    void mvelExceptionWithCause() {
        Throwable cause = new IllegalStateException("root cause");
        MVELException ex = new MVELException("wrapped", "a + b", 2, 3, cause);
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void mvelParseExceptionExtendsMvelException() {
        MVELParseException ex = new MVELParseException("bad syntax", "foo(", 1, 4);
        assertThat(ex).isInstanceOf(MVELException.class);
        assertThat(ex).isInstanceOf(RuntimeException.class);
        assertThat(ex.getExpression()).isEqualTo("foo(");
    }

    @Test
    void transpilerExceptionExtendsMvelException() {
        MVELTranspilerException ex = new MVELTranspilerException("rewrite failed", "x !. y", 1, 3);
        assertThat(ex).isInstanceOf(MVELException.class);
        assertThat(ex.getExpression()).isEqualTo("x !. y");
    }

    @Test
    void interpreterExceptionExtendsMvelException() {
        InterpreterException ex = new InterpreterException("eval failed", 1, 5, "x + y", "x", null);
        assertThat(ex).isInstanceOf(MVELException.class);
        assertThat(ex.getExpression()).isEqualTo("x + y");
        assertThat(ex.getLine()).isEqualTo(1);
        assertThat(ex.getColumn()).isEqualTo(5);
        assertThat(ex.getSubExpression()).isEqualTo("x");
    }

    @Test
    void classFilterExceptionExtendsMvelException() {
        var violation = new ClassFilterException.Violation("java.lang.Runtime", 1, 10, "blocked");
        ClassFilterException ex = new ClassFilterException(List.of(violation));
        assertThat(ex).isInstanceOf(MVELException.class);
    }

    @Test
    void compilationExceptionExtendsMvelException() {
        MVELCompilationException ex = new MVELCompilationException(
                "javac failed", "bad expression", 1, 0, "generated:5:3 missing ;");
        assertThat(ex).isInstanceOf(MVELException.class);
        assertThat(ex.getJavacErrors()).isEqualTo("generated:5:3 missing ;");
    }

    @Test
    void compiledPathWrapsJavacErrorInMVELCompilationException() {
        assertThatThrownBy(() ->
                MVEL.COMPILED.executeExpression("undefinedVar123xyz", new HashSet<>(), new HashMap<>()))
                .isInstanceOf(MVELCompilationException.class)
                .hasMessageNotContaining("GeneratorEvaluator__");
    }

    @Test
    void compiledPathThrowsMvelParseExceptionForInvalidSyntax() {
        assertThatThrownBy(() ->
                MVEL.COMPILED.executeExpression("(((", new HashSet<>(), new HashMap<>()))
                .isInstanceOf(MVELParseException.class);
    }

    @Test
    void interpretedPathThrowsMvelParseExceptionForInvalidSyntax() {
        assertThatThrownBy(() ->
                MVEL.INTERPRETED.executeExpression("(((", new HashSet<>(), new HashMap<>()))
                .isInstanceOf(MVELParseException.class);
    }

    @Test
    void interpretedPathThrowsInterpreterExceptionForUndefinedVar() {
        assertThatThrownBy(() ->
                MVEL.INTERPRETED.executeExpression("undefinedVar123xyz", new HashSet<>(), new HashMap<>()))
                .isInstanceOf(InterpreterException.class)
                .hasMessageContaining("undefinedVar123xyz");
    }

    @Test
    void interpretedPathErrorsAreMvelExceptions() {
        assertThatThrownBy(() ->
                MVEL.INTERPRETED.executeExpression("1 / 0", new HashSet<>(), new HashMap<>()))
                .isInstanceOf(MVELException.class);
    }
}
