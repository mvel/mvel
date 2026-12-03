package org.mvel3;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MVELExceptionHierarchyTest {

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
}
