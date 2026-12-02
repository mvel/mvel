package org.mvel3.interpreter;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.*;
import org.mvel3.parser.MvelParser;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class Mvel3InterpreterTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    private Object evalInterpreted(String expr, Map<String, Object> vars) {
        ParseTree tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expr);
        EvalContext ctx = new EvalContext(vars);
        return new Mvel3InterpreterVisitor(expr).evaluate(tree, ctx);
    }

    private Object evalCompiled(String expr, Map<String, Object> vars) {
        MVEL mvel = new MVEL();
        return mvel.executeExpression(expr, getImports(), vars);
    }

    private void assertParity(String expr) {
        assertParity(expr, new HashMap<>());
    }

    private void assertParity(String expr, Map<String, Object> vars) {
        Object interpreted = evalInterpreted(expr, new HashMap<>(vars));
        Object compiled = evalCompiled(expr, new HashMap<>(vars));
        assertThat(interpreted)
                .as("Parity check for: %s\n  interpreted=%s (%s)\n  compiled=%s (%s)",
                        expr,
                        interpreted, interpreted == null ? "null" : interpreted.getClass().getSimpleName(),
                        compiled, compiled == null ? "null" : compiled.getClass().getSimpleName())
                .isEqualTo(compiled);
    }

    static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }

    // --- Literals ---

    @Test
    void integerLiteral() {
        assertParity("42");
    }

    @Test
    void longLiteral() {
        assertParity("42L");
    }

    @Test
    void doubleLiteral() {
        assertParity("3.14");
    }

    @Test
    void floatLiteral() {
        assertParity("3.14f");
    }

    @Test
    void stringLiteral() {
        assertParity("\"hello world\"");
    }

    @Test
    void booleanLiterals() {
        assertParity("true");
        assertParity("false");
    }

    @Test
    void nullLiteral() {
        assertParity("null");
    }

    // --- Variable access ---

    @Test
    void variableAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 42);
        assertParity("x", vars);
    }

    @Test
    void stringVariableAccess() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "hello");
        assertParity("name", vars);
    }

    // --- Arithmetic ---

    @Test
    void integerAddition() {
        assertParity("1 + 2");
    }

    @Test
    void integerSubtraction() {
        assertParity("10 - 3");
    }

    @Test
    void integerMultiplication() {
        assertParity("4 * 5");
    }

    @Test
    void integerDivision() {
        assertParity("10 / 3");
    }

    @Test
    void integerModulo() {
        assertParity("10 % 3");
    }

    @Test
    void doubleArithmetic() {
        assertParity("3.14 + 2.0");
    }

    @Test
    void mixedIntDoubleArithmetic() {
        assertParity("10 + 3.5");
    }

    @Test
    void parenthesisedArithmetic() {
        assertParity("(2 + 3) * 4");
    }

    @Test
    void arithmeticWithVariables() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 10);
        vars.put("b", 3);
        assertParity("a + b", vars);
        assertParity("a * b", vars);
        assertParity("a - b", vars);
    }

    @Test
    void complexArithmetic() {
        assertParity("(10 * 5) * 2 / 3");
    }

    // --- String concatenation ---

    @Test
    void stringConcatenation() {
        assertParity("\"hello\" + \" \" + \"world\"");
    }

    @Test
    void stringConcatWithVariable() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "world");
        assertParity("\"hello \" + name", vars);
    }

    @Test
    void stringConcatWithNumber() {
        assertParity("\"value: \" + 42");
    }

    // --- Comparison ---

    @Test
    void comparisonOperators() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 10);
        vars.put("b", 20);
        assertParity("a == b", vars);
        assertParity("a != b", vars);
        assertParity("a < b", vars);
        assertParity("a > b", vars);
        assertParity("a <= b", vars);
        assertParity("a >= b", vars);
    }

    // --- Logical ---

    @Test
    void logicalOperators() {
        assertParity("true && true");
        assertParity("true && false");
        assertParity("false || true");
        assertParity("false || false");
    }

    @Test
    void nullComparison() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertParity("x == null", vars);
        assertParity("x != null", vars);
    }

    // --- Unary ---

    @Test
    void unaryNegation() {
        assertParity("-5");
    }

    @Test
    void unaryNot() {
        assertParity("!true");
        assertParity("!false");
    }

    @Test
    void unaryPlus() {
        assertParity("+5");
    }

    @Test
    void unaryNegationWithVariable() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        assertParity("-x", vars);
    }

    // --- Ternary ---

    @Test
    void ternaryTrue() {
        assertParity("true ? 1 : 2");
    }

    @Test
    void ternaryFalse() {
        assertParity("false ? 1 : 2");
    }

    @Test
    void ternaryWithExpression() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        assertParity("x > 5 ? \"big\" : \"small\"", vars);
    }

    @Test
    void nestedTernary() {
        assertParity("false ? true ? 9 : 5 : 1");
    }

    // --- Property access ---

    @Test
    void propertyAccessViaGetter() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("test");
        vars.put("foo", foo);
        assertParity("foo.name", vars);
    }

    @Test
    void deepPropertyAccess() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        vars.put("foo", foo);
        assertParity("foo.bar.name", vars);
    }

    @Test
    void booleanPropertyAccess() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        vars.put("foo", foo);
        assertParity("foo.bar.woof", vars);
    }

    // --- Method calls ---

    @Test
    void methodCallOnObject() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("test");
        vars.put("foo", foo);
        assertParity("foo.getName()", vars);
    }

    @Test
    void methodCallWithArg() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        vars.put("foo", foo);
        assertParity("foo.toUC(\"hello\")", vars);
    }

    @Test
    void chainedMethodAndConcat() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("xxx");
        vars.put("foo", foo);
        Bar bar = new Bar();
        bar.setName("yyy");
        vars.put("bar", bar);
        assertParity("foo.getName() + bar.getName()", vars);
    }

    @Test
    void methodCallOnString() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "hello");
        assertParity("name.length()", vars);
        assertParity("name.toUpperCase()", vars);
    }

    // --- Public API: MVEL.eval() ---

    @Test
    void mvelEvalSimpleExpression() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        vars.put("y", 20);
        Object result = MVEL.eval("x + y", vars);
        assertThat(result).isEqualTo(30);
    }

    @Test
    void mvelEvalPropertyAccess() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("test");
        vars.put("foo", foo);
        Object result = MVEL.eval("foo.name", vars);
        assertThat(result).isEqualTo("test");
    }

    @Test
    void mvelEvalTernary() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", 10);
        Object result = MVEL.eval("x > 5 ? \"big\" : \"small\"", vars);
        assertThat(result).isEqualTo("big");
    }

    @Test
    void mvelEvalStringConcat() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "world");
        Object result = MVEL.eval("\"Hello \" + name", vars);
        assertThat(result).isEqualTo("Hello world");
    }

    // --- Comprehensive parity ---

    @Test
    void logicalShortCircuit() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        Object result = evalInterpreted("x == null || x.toString() != null", vars);
        assertThat(result).isEqualTo(true);
    }

    @Test
    void complexExpression() {
        Map<String, Object> vars = new HashMap<>();
        Foo foo = new Foo();
        foo.setName("test");
        vars.put("foo", foo);
        vars.put("threshold", 3);
        assertParity("foo.name.length() > threshold ? \"long\" : \"short\"", vars);
    }

    @Test
    void arithmeticPrecedence() {
        assertParity("2 + 3 * 4");
        assertParity("(2 + 3) * 4");
        assertParity("10 - 2 * 3 + 1");
    }

    @Test
    void mixedPropertyAndArithmetic() {
        Map<String, Object> vars = new HashMap<>();
        Bar bar = new Bar();
        vars.put("bar", bar);
        assertParity("bar.age + 1", vars);
        assertParity("bar.age * 2", vars);
    }

    @Test
    void integerAge() {
        Map<String, Object> vars = new HashMap<>();
        Bar bar = new Bar();
        vars.put("bar", bar);
        assertParity("bar.age", vars);
    }
}
