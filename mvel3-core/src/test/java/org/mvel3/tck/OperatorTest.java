package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Bar;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

class OperatorTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanTrue(ExecutionMode mode) {
        assertEval(mode, "true", true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanFalse(ExecutionMode mode) {
        assertEval(mode, "false", false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullLiteral(ExecutionMode mode) {
        assertEval(mode, "null", null);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndInt(ExecutionMode mode) {
        Object result = eval(mode, "a & b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0F);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrInt(ExecutionMode mode) {
        Object result = eval(mode, "a | b", new HashMap<>(Map.of("a", 0xF0, "b", 0x0F)));
        assertThat(result).isEqualTo(0xFF);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseXorInt(ExecutionMode mode) {
        Object result = eval(mode, "a ^ b", new HashMap<>(Map.of("a", 0xFF, "b", 0x0F)));
        assertThat(result).isEqualTo(0xF0);
        assertThat(result.getClass()).isEqualTo(Integer.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndLongWidens(ExecutionMode mode) {
        Object result = eval(mode, "a & b", new HashMap<>(Map.of("a", 0xFFL, "b", 0x0F)));
        assertThat(result).isEqualTo(0x0FL);
        assertThat(result.getClass()).isEqualTo(Long.class);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void equalityOperators(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("a", 10, "b", 20);
        assertEval(mode, "a == b", vars, false);
        assertEval(mode, "a != b", vars, true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void relationalOperators(ExecutionMode mode) {
        Map<String, Object> vars = Map.of("a", 10, "b", 20);
        assertEval(mode, "a < b", vars, true);
        assertEval(mode, "a > b", vars, false);
        assertEval(mode, "a <= b", vars, true);
        assertEval(mode, "a >= b", vars, false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nullComparison(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertEval(mode, "x == null", vars, true);
        assertEval(mode, "x != null", vars, false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void logicalAnd(ExecutionMode mode) {
        assertEval(mode, "true && true", true);
        assertEval(mode, "true && false", false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void logicalOr(ExecutionMode mode) {
        assertEval(mode, "false || true", true);
        assertEval(mode, "false || false", false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void logicalShortCircuit(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertEval(mode, "x == null || x.toString() != null", vars, true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unaryNot(ExecutionMode mode) {
        assertEval(mode, "!true", false);
        assertEval(mode, "!false", true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfTrue(ExecutionMode mode) {
        assertThat(eval(mode, "x instanceof String",
                                                  new HashMap<>(Map.of("x", "hello"))))
                .isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfFalse(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.COMPILED, "instanceof type checking");
        assertThat(eval(mode, "x instanceof String",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfNull(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", null);
        assertThat(eval(mode, "x instanceof String", vars))
                .isEqualTo(false);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void instanceOfImportedType(ExecutionMode mode) {
        assertThat(eval(mode, "x instanceof Integer",
                                                  new HashMap<>(Map.of("x", 42))))
                .isEqualTo(true);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intComparisonDoesNotWidenToDouble(ExecutionMode mode) {
        Object result = eval(mode, "a < b", new HashMap<>(Map.of("a", 3, "b", 5)));
        assertThat(result).isEqualTo(true);
        assertThat(result.getClass()).isEqualTo(Boolean.class);
    }

    private static Set<String> getOperatorTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(org.mvel3.Address.class.getCanonicalName());
        imports.add(org.mvel3.Foo.class.getCanonicalName());
        imports.add(org.mvel3.Person.class.getCanonicalName());
        return imports;
    }

    @Test
    void infixContainsOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("list contains item")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isTrue();
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isFalse();
    }

    @Test
    void unregisteredOperatorError() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        try {
            MVEL.<Object>map(Declaration.from(types))
                .<Boolean>out(Boolean.class)
                .expression("a foo b")
                .imports(getOperatorTestImports())
                .compile();
            fail("Expected exception for unregistered operator");
        } catch (Exception e) {
            assertThat(e.getMessage()).contains("Unknown operator 'foo'");
        }
    }

    @Test
    void parameterizedInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a strsim(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void multiArgInfixOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a multisim(0.5, \"exact\") b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestMultiArgStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    @Test
    void instanceOperatorPerCall() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }


    @Test
    void instanceOperatorWithVariableArg() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));
        types.put("threshold", Type.type(double.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a isim(threshold) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestInstanceStrsimOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO", "threshold", 0.5))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world", "threshold", 0.5))).isEqualTo(0.0);
    }

    @Test
    void imperfectNamedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("list", Type.type(List.class, "<String>"));
        types.put("item", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("list ~contains item")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestContainsOperator.class)
                    .addOperator(org.mvel3.operator.TestFuzzyContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "b"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("list", List.of("a", "b", "c"), "item", "z"))).isEqualTo(0.0);
    }


    @Test
    void imperfectSymbolicOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a ~==(0.5) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.operator.TestFuzzyEqualsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "world"))).isEqualTo(0.0);
    }

    @Test
    void managedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(String.class));
        types.put("b", Type.type(String.class));

        org.mvel3.operator.OperatorRegistry registry = new org.mvel3.operator.OperatorRegistry();
        registry.register(org.mvel3.operator.TestManagedStrsimOperator.class);
        registry.registerInstance("msim", new org.mvel3.operator.TestManagedStrsimOperator("exact"));

        Evaluator<Map<String, Object>, Void, Double> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Double>out(Double.class)
                    .expression("a msim(0.5) b")
                    .imports(getOperatorTestImports())
                    .operatorRegistry(registry)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", "hello", "b", "hello"))).isEqualTo(1.0);
        assertThat(evaluator.eval(Map.of("a", "hello", "b", "HELLO"))).isEqualTo(0.0);
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getOperatorTestImports(), vars);
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileBlock(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getOperatorTestImports()).compile();
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileExpression(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).expression(expression).imports(getOperatorTestImports()).compile();
    }

    @Test
    void comparableOperations() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 0L);
        assertThat(executeExpression("a == 0", vars)).isEqualTo(true);
    }

    @Test
    void boxedNumericEqualityComparesValues() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("a", 1000);
        vars.put("b", 1000);
        assertThat(executeExpression("a == b", vars)).isEqualTo(true);
        assertThat(executeExpression("a != b", vars)).isEqualTo(false);
    }

    @Test
    void booleanExpressionType() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertThat(executeExpression("foo != null", vars)).isEqualTo(true);
        assertThat(executeExpression("foo != null", vars)).isInstanceOf(Boolean.class);
    }

    @Disabled("mvel3 may not detect undefined variables at compile time for simple expressions")
    @Test
    void strongTypingUndefinedVar() {
        assertThatThrownBy(() -> executeExpression("blah", Collections.emptyMap()));
    }

    @Disabled("mvel3 may not detect type mismatch for arithmetic on String")
    @Test
    void strongTypingTypeMismatch() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("blah", "hello");
        assertThatThrownBy(() -> executeExpression("1-blah", vars));
    }

    @Test
    void strongTyping3CompilationError() {
        assertThatThrownBy(() -> compileExpression("foo.toUC(100.5",
                                                   Declaration.of("foo", Foo.class)));
    }

    @Test
    void strictStrongTypingCompilationErrors1() {
        assertThatThrownBy(() -> compileBlock("System.out.println($ba); return true;",
                                              Declaration.of("$bar", Bar.class)));
    }

    @Test
    void strictStrongTypingCompilationErrors2() {
        assertThatThrownBy(() -> compileBlock("var x_a = new Foo244($ba); return x_a;",
                                              Declaration.of("$bar", Bar.class)));
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void andOpLiteral(ExecutionMode mode) {
        assertEval(mode, "true && true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void literalUnionWithComparison(ExecutionMode mode) {
        assertEval(mode, "1 == 1 && (\"Hello\".toUpperCase().matches(\"[A-Z]{0,5}\"))", true);
    }
}
