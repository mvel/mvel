package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mvel3.Bar;
import org.mvel3.Base;
import org.mvel3.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.MiscTestClass;
import org.mvel3.Order;
import org.mvel3.TestInterface;
import org.mvel3.Type;
import org.mvel3.internal.TestContainsOperator;
import org.mvel3.internal.TestFuzzyContainsOperator;
import org.mvel3.internal.TestFuzzyEqualsOperator;
import org.mvel3.internal.TestInstanceStrsimOperator;
import org.mvel3.internal.TestManagedStrsimOperator;
import org.mvel3.internal.TestMultiArgStrsimOperator;
import org.mvel3.internal.TestStrsimOperator;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.transpiler.context.Declaration;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

public class OperatorTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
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
                    .addOperator(TestContainsOperator.class)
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
                    .addOperator(TestStrsimOperator.class)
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
                    .addOperator(TestMultiArgStrsimOperator.class)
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
                    .addOperator(TestInstanceStrsimOperator.class)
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
                    .addOperator(TestInstanceStrsimOperator.class)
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
                    .addOperator(TestContainsOperator.class)
                    .addOperator(TestFuzzyContainsOperator.class)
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
                    .addOperator(TestFuzzyEqualsOperator.class)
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
        registry.register(TestManagedStrsimOperator.class);
        registry.registerInstance("msim", new TestManagedStrsimOperator("exact"));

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

    // --- Ported temporal/in/matches operator tests (from DrlCatchAllTest #579) ---

    @Test
    void temporalAfterOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("a after b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.AfterOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10L, "b", 5L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 5L, "b", 10L))).isFalse();
        assertThat(evaluator.eval(Map.of("a", 5L, "b", 5L))).isFalse();
    }

    @Test
    void temporalBeforeOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("a before b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.BeforeOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 5L, "b", 10L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 10L, "b", 5L))).isFalse();
    }

    @Test
    void temporalAfterWithOr() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));
        types.put("c", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("(a after b) || (a after c)")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.AfterOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10L, "b", 5L, "c", 20L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 1L, "b", 5L, "c", 10L))).isFalse();
    }

    @Test
    void temporalAfterWithArgs() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("a after(3L, 10L) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.AfterOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10L, "b", 5L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 100L, "b", 5L))).isFalse();
        assertThat(evaluator.eval(Map.of("a", 6L, "b", 5L))).isFalse();
    }

    @Test
    void matchesOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name matches \"[a-z]+\"")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.MatchesOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "hello"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "Hello123"))).isFalse();
    }

    @Test
    void inOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("item", Type.type(String.class));
        types.put("items", Type.type(List.class, "<String>"));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("item in items")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.ContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("item", "b", "items", List.of("a", "b", "c")))).isTrue();
        assertThat(evaluator.eval(Map.of("item", "z", "items", List.of("a", "b", "c")))).isFalse();
    }

    @Test
    void inOperatorWithListLiteral() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name in [\"alice\", \"bob\", \"charlie\"]")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.ContainsOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "bob"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "dave"))).isFalse();
    }

    @Test
    void startsWithOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name startsWith \"M\"")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StartsWithOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "John"))).isFalse();
    }

    @Test
    void endsWithOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name endsWith \"K\"")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.EndsWithOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "MarK"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "Mark"))).isFalse();
    }

    @Test
    void strLengthOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name strLength 4")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StrLengthOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "Jonathan"))).isFalse();
    }

    @Test
    void strOperatorStartsWith() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name str(\"startsWith\") \"M\"")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StrOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "John"))).isFalse();
    }

    @Test
    void strOperatorEndsWith() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name str(\"endsWith\") \"rk\"")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StrOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "John"))).isFalse();
    }

    @Test
    void strOperatorLength() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("name str(\"length\") 4")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StrOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isTrue();
        assertThat(evaluator.eval(Map.of("name", "Jonathan"))).isFalse();
    }

    @Test
    void includesOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("a includes(5L) b")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.IncludesOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10L, "b", 12L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 10L, "b", 20L))).isFalse();
        assertThat(evaluator.eval(Map.of("a", 10L, "b", 10L))).isTrue();
    }

    @Test
    void notStartsWithOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("name", Type.type(String.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("!(name startsWith \"M\")")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.StartsWithOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("name", "Mark"))).isFalse();
        assertThat(evaluator.eval(Map.of("name", "John"))).isTrue();
    }

    @Test
    void negatedOperator() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("!(a after b)")
                    .imports(getOperatorTestImports())
                    .addOperator(org.mvel3.tck.operators.AfterOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10L, "b", 5L))).isFalse();
        assertThat(evaluator.eval(Map.of("a", 5L, "b", 10L))).isTrue();
    }

    @Test
    void temporalAfterWithUnitArgs() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("a", Type.type(long.class));
        types.put("b", Type.type(long.class));

        Set<String> imports = new HashSet<>(getOperatorTestImports());
        imports.add(org.mvel3.units.Quantity.class.getCanonicalName());
        imports.add(org.mvel3.units.Time.class.getCanonicalName());
        imports.add(org.mvel3.units.temporal.TemporalUnits.class.getCanonicalName());

        Set<String> staticImports = new HashSet<>();
        staticImports.add("org.mvel3.units.temporal.TemporalUnits.s");
        staticImports.add("org.mvel3.units.temporal.TemporalUnits.ms");
        staticImports.add("org.mvel3.units.temporal.TemporalUnits.min");
        staticImports.add("org.mvel3.units.temporal.TemporalUnits.h");
        staticImports.add("org.mvel3.units.temporal.TemporalUnits.d");

        Evaluator<Map<String, Object>, Void, Boolean> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<Boolean>out(Boolean.class)
                    .expression("a after(5s, 10s) b")
                    .imports(imports)
                    .staticImports(staticImports)
                    .addOperator(org.mvel3.tck.operators.AfterTemporalOperator.class)
                    .compile();

        assertThat(evaluator.eval(Map.of("a", 10000L, "b", 3000L))).isTrue();
        assertThat(evaluator.eval(Map.of("a", 100000L, "b", 3000L))).isFalse();
        assertThat(evaluator.eval(Map.of("a", 4000L, "b", 3000L))).isFalse();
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

    @Test
    void strongTypingUndefinedVar() {
        assertThatThrownBy(() -> executeExpression("blah", Collections.emptyMap()));
    }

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

    // --- from ComparisonAdaptedTest ---

    private static Set<String> getComparisonTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(org.mvel3.operators.Operators.class.getCanonicalName());
        return imports;
    }

    private static Map<String, Object> createComparisonTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new MiscTestClass());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new TestInterface() {
            public String getName() {return "FOOBAR!";}

            public boolean isFoo()  {return true;}
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new Date(System.currentTimeMillis()));
        map.put("list", new ArrayList<>(List.of("Happy!")));
        map.put("sentence", "The quick brown fox jumps over the lazy dog");
        Base base = new Base();
        map.put("fun", base.fun);
        map.put("funMap", base.funMap);
        map.put("fooMap", base.fooMap);
        map.put("data", base.data);
        map.put("things", base.things);
        map.put("this", base);
        map.put("ctx", map);
        return map;
    }

    private static Object evalWithComparisonTestMap(String expression) {
        return new MVEL().executeExpression(expression, getComparisonTestImports(), createComparisonTestMap());
    }

    @Test
    void booleanOperator() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == true")).isEqualTo(true);
    }

    @Test
    void booleanOperator2() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == false")).isEqualTo(false);
    }

    @Test
    void booleanOperatorNoSpaceBefore() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof== true")).isEqualTo(true);
    }

    @Test
    void booleanOperatorNoSpaceAfter() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof ==false")).isEqualTo(false);
    }

    @Test
    void booleanOperatorSpaced() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof == true")).isEqualTo(true);
    }

    @Test
    void booleanOperatorNoSpaces() {
        assertThat(evalWithComparisonTestMap("foo.bar.woof==false")).isEqualTo(false);
    }

    @Test
    void textComparison() {
        assertThat(evalWithComparisonTestMap("foo.bar.name == \"dog\"")).isEqualTo(true);
    }

    @Test
    void neTextComparison() {
        assertThat(evalWithComparisonTestMap("foo.bar.name != \"foo\"")).isEqualTo(true);
    }

    @Test
    void chor() {
        assertThat(evalWithComparisonTestMap("a != null ? a : (b != null ? b : c)")).isEqualTo("cat");
    }

    @Test
    void chorWithLiteral() {
        assertThat(evalWithComparisonTestMap("a != null ? a : \"fubar\"")).isEqualTo("fubar");
    }

    @Test
    void nullCompare() {
        assertThat(evalWithComparisonTestMap("c != null")).isEqualTo(true);
    }

    @Test
    void lessThanWithTypeHint() {
        assertThat(evalWithComparisonTestMap("pi#double# < 3.15")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("pi#double# <= 3.14")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("pi#double# > 3.14")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("pi#double# >= 3.14")).isEqualTo(true);
    }

    @Test
    void negationWithVariable() {
        assertThat(evalWithComparisonTestMap("!fun && !fun")).isEqualTo(true);
    }

    @Test
    void negationMixed() {
        assertThat(evalWithComparisonTestMap("fun && !fun")).isEqualTo(false);
    }

    @Test
    void negationGrouped() {
        assertThat(evalWithComparisonTestMap("!(fun && fun)")).isEqualTo(true);
    }

    @Test
    void negationGroupedNoNegate() {
        assertThat(evalWithComparisonTestMap("(fun && fun)")).isEqualTo(false);
    }

    @Test
    void negationBlockSyntax() {
        assertThat(evalWithComparisonTestMap("var s = false; var t = !s; return t;")).isEqualTo(true);
    }

    @Test
    void regEx() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\")")).isEqualTo(true);
    }

    @Test
    void regExNegate() {
        assertThat(evalWithComparisonTestMap("!(foo.bar.name.matches(\"[a-z].+\"))")).isEqualTo(false);
    }

    @Test
    void regExWithAnd() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\") && foo.bar.name != null")).isEqualTo(true);
    }

    @Test
    void regExWithAndNoSpaces() {
        assertThat(evalWithComparisonTestMap("foo.bar.name.matches(\"[a-z].+\")&&foo.bar.name!=null")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blankStringIsEmpty(ExecutionMode mode) {
        assertEval(mode, "\"\".isEmpty()", true);
    }

    @Test
    void blankVariableIsEmpty() {
        assertThat(evalWithComparisonTestMap("BWAH.isEmpty()")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayListIsEmpty(ExecutionMode mode) {
        assertEval(mode, "new java.util.ArrayList().isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListNotEmpty(ExecutionMode mode) {
        assertEval(mode, "![\"a\"].isEmpty()", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void newArrayListNotEmptyIsFalse(ExecutionMode mode) {
        assertEval(mode, "!new java.util.ArrayList().isEmpty()", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleElementListIsEmptyFalse(ExecutionMode mode) {
        assertEval(mode, "[\"a\"].isEmpty()", false);
    }

    @Test
    void instanceCheckString() {
        assertThat(evalWithComparisonTestMap("c instanceof java.lang.String")).isEqualTo(true);
    }

    @Test
    void instanceCheckStringNotInteger() {
        assertThat(evalWithComparisonTestMap("pi instanceof java.lang.Integer")).isEqualTo(false);
    }

    @Test
    void instanceCheckFoo() {
        assertThat(evalWithComparisonTestMap("foo instanceof org.mvel3.Foo")).isEqualTo(true);
    }

    @Test
    void containsHappy() {
        assertThat(evalWithComparisonTestMap("list.contains(\"Happy!\")")).isEqualTo(true);
    }

    @Test
    void containsFoobie() {
        assertThat(evalWithComparisonTestMap("list.contains(\"Foobie\")")).isEqualTo(false);
    }

    @Test
    void containsFox() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"fox\")")).isEqualTo(true);
    }

    @Test
    void containsMike() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"mike\")")).isEqualTo(false);
    }

    @Test
    void containsMikeNegated() {
        assertThat(evalWithComparisonTestMap("!(sentence.contains(\"mike\"))")).isEqualTo(true);
    }

    @Test
    void containsWithBlockVar() {
        assertThat(evalWithComparisonTestMap("var bwahbwah = \"mikebrock\"; var testVar10 = \"mike\"; return bwahbwah.contains(testVar10);")).isEqualTo(true);
    }

    @Test
    void containsFoxDuplicate() {
        assertThat(evalWithComparisonTestMap("sentence.contains(\"fox\")")).isEqualTo(true);
    }

    @Test
    void soundex() {
        assertThat(evalWithComparisonTestMap("Operators.soundslike(\"Robert\", \"Rupert\")")).isEqualTo(true);
    }

    @Test
    void soundex2() {
        assertThat(evalWithComparisonTestMap("Operators.soundslike(\"cat\", \"kat\")")).isEqualTo(true);
    }

    @Test
    void soundex3() {
        assertThat(evalWithComparisonTestMap("Operators.soundslike(\"Mark\", \"Marque\")")).isEqualTo(true);
    }

    @Test
    void similarity1() {
        assertThat((float) evalWithComparisonTestMap("Operators.strsim(\"foobar\", \"fubar\")")).isGreaterThan(0.0f);
    }

    @Test
    void soundex4() {
        assertThat(evalWithComparisonTestMap("Operators.soundslike(\"cat\", \"dog\")")).isEqualTo(false);
    }

    @Test
    void soundex5() {
        assertThat(evalWithComparisonTestMap("Operators.soundslike(\"hello\", \"jello\")")).isEqualTo(false);
    }


    @Test
    void funMapInstanceOfMap() {
        assertThat(evalWithComparisonTestMap("funMap instanceof java.util.Map")).isEqualTo(true);
    }

    @Test
    void dataEqualsCat() {
        assertThat(evalWithComparisonTestMap("data == \"cat\"")).isEqualTo(true);
    }

    @Test
    void dateComparison() {
        assertThat(evalWithComparisonTestMap("dt1.before(dt2)")).isEqualTo(true);
    }

    @Test
    void convertableTo() {
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, String.class)")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, Long.class)")).isEqualTo(true);
        assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, Integer.class)")).isEqualTo(true);
    }

    @Test
    void stringEquals() {
        assertThat(evalWithComparisonTestMap("ipaddr == \"10.1.1.2\"")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void charComparisonGreaterThan(ExecutionMode mode) {
        assertEval(mode, "'z' > 'a'", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void charComparisonLessThan(ExecutionMode mode) {
        assertEval(mode, "'z' < 'a'", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira100b(ExecutionMode mode) {
        assertEval(mode, "(8 / 10) * 100 <= 80", (8 / 10) * 100 <= 80);
    }

    @Test
    void isDefOperator() {
        assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx)")).isEqualTo(true);
    }

    @Test
    void isDefOperator2() {
        assertThat(evalWithComparisonTestMap("Operators.isdef(\"nonexistent\", ctx)")).isEqualTo(false);
    }

    @Test
    void isDefOperator3() {
        assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) && data == \"cat\"")).isEqualTo(true);
    }

    @Test
    void isDefOperator4() {
        assertThat(evalWithComparisonTestMap("!Operators.isdef(\"nonexistent\", ctx)")).isEqualTo(true);
    }

    @Test
    void isDefOperator5() {
        assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) ? data : \"default\"")).isEqualTo("cat");
    }

    @Test
    void isDefOperator6() {
        assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) && Operators.isdef(\"sentence\", ctx)")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira152(ExecutionMode mode) {
        assertEval(mode, "1== -(-1)", true);
    }

    @Test
    void jira157() {
        assertThat(new MVEL().executeExpression("1 == ((byte) 1)")).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira181(ExecutionMode mode) {
        assertEval(mode, "0<-1", false);
    }

    @Test
    void stringCoercionForComparison() {
        assertThat(evalWithComparisonTestMap("36 > 242")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("\"36\"#int# > 242")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("36 > \"242\"#int#")).isEqualTo(false);
        assertThat(evalWithComparisonTestMap("\"36\".compareTo(\"242\") > 0")).isEqualTo(true);
    }

    // --- from LiteralBooleanPrecedenceAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanLiteralPrecedenceAndOrTrue(ExecutionMode mode) {
        assertEval(mode, "true && false && false || true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueOrTrueAndFalse(ExecutionMode mode) {
        assertEval(mode, "true || true && false", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "true || false && false", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseOrTrueAndTrue(ExecutionMode mode) {
        assertEval(mode, "false || true && true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseAndTrueOrTrue(ExecutionMode mode) {
        assertEval(mode, "false && true || true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseOrFalseAndFalseOrTrue(ExecutionMode mode) {
        assertEval(mode, "false || false && false || true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trueAndTrueOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "true && true || false && false", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void falseAndFalseOrFalseAndFalse(ExecutionMode mode) {
        assertEval(mode, "false && false || false && false", false);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allAndShouldBeTrue(ExecutionMode mode) {
        assertEval(mode, "true && true && true", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void allOrShouldBeFalse(ExecutionMode mode) {
        assertEval(mode, "false || false || false", false);
    }

    @Test
    void booleanLiteralConsistency() {
        String[] expressions = {
            "true && false && false || true",
            "true || true && false",
            "true || false && false",
            "false || true && true",
            "false && true || true",
            "false || false && false || true",
            "true && true || false && false",
            "false && false || false && false"
        };
        for (String expr : expressions) {
            Object first = new MVEL().executeExpression(expr);
            Object second = new MVEL().executeExpression(expr);
            assertThat(second).as("Inconsistent result for: " + expr).isEqualTo(first);
        }
    }

    @Test
    void booleanLiteralsMatchVariables() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("T", true);
        vars.put("F", false);
        String[][] pairs = {
            {"true && false && false || true",    "T && F && F || T"},
            {"true || true && false",             "T || T && F"},
            {"true || false && false",            "T || F && F"},
            {"false || true && true",             "F || T && T"},
            {"false && true || true",             "F && T || T"},
            {"true && true || false && false",    "T && T || F && F"},
        };
        MVEL mvel = new MVEL();
        for (String[] pair : pairs) {
            Object literal = mvel.executeExpression(pair[0]);
            Object variable = mvel.executeExpression(pair[1], Set.of(), vars);
            assertThat(variable).as("Mismatch for: " + pair[0]).isEqualTo(literal);
        }
    }

    // --- from EqualityComparisonAdaptedTest ---

    private static final Class<?>[] EQUALITY_PRIMITIVE_WRAPPER_TYPES = new Class<?>[]{
            Integer.class, Long.class, Byte.class, Short.class, Float.class, Double.class
    };

    private static final String[] EQUALITY_OPERATORS = new String[]{"==", "!="};
    private static final boolean[] EQUALITY_NULL_ON_LEFT = new boolean[]{true, false};

    private static final Set<String> EQUALITY_IMPORTS = Set.of(
            BigInteger.class.getCanonicalName(),
            BigDecimal.class.getCanonicalName());

    static Collection<Object[]> equalityRuleParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : EQUALITY_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }

    private static String getPropertyName(Class<?> clazz) {
        String name = clazz.getSimpleName();
        return Character.toLowerCase(name.charAt(0)) + name.substring(1) + "Value";
    }

    static Collection<Object[]> equalityCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : EQUALITY_OPERATORS) {
            for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                parameterData.add(new Object[]{operator, nullOnLeft});
            }
        }
        return parameterData;
    }

    static Collection<Object[]> equalityBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{BigInteger.class, BigDecimal.class}) {
            for (String op : EQUALITY_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, op, nullOnLeft});
                }
            }
        }
        return parameterData;
    }

    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("equalityRuleParams")
    void equalityCompareWithNullPrimitiveWrappers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"0\")";
        String expression = nullPropertyOnLeft
                ? propertyName + " " + operator + " " + instanceValueString
                : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, EQUALITY_IMPORTS, vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }

    @ParameterizedTest(name = "Character {0} nullPropertyOnLeft={1}")
    @MethodSource("equalityCharacterParams")
    void equalityCompareWithNullCharacter(String operator, boolean nullPropertyOnLeft) {
        String expression = nullPropertyOnLeft
                ? "charValue " + operator + " 'a'"
                : "'a' " + operator + " charValue";
        Map<String, Object> vars = new HashMap<>();
        vars.put("charValue", null);
        Object result = new MVEL().executeExpression(expression, Collections.emptySet(), vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("equalityBigNumberParams")
    void equalityCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"0\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object  result   = new MVEL().executeExpression(expression, EQUALITY_IMPORTS, vars);
        boolean expected = "!=".equals(operator);
        assertThat(result).isEqualTo(expected);
    }

    // --- from RelationalComparisonAdaptedTest ---

    private static final Class<?>[] RELATIONAL_BIG_NUMBER_TYPES = new Class<?>[]{
            BigInteger.class, BigDecimal.class
    };

    private static final String[] RELATIONAL_OPERATORS = new String[]{">", ">=", "<", "<="};

    private static final Set<String> RELATIONAL_IMPORTS = Set.of(
            BigInteger.class.getCanonicalName(),
            BigDecimal.class.getCanonicalName());

    static Collection<Object[]> relationalPrimitiveParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                parameterData.add(new Object[]{type, operator});
            }
        }
        return parameterData;
    }

    static Collection<Object[]> relationalBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : RELATIONAL_BIG_NUMBER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                parameterData.add(new Object[]{type, operator});
            }
        }
        return parameterData;
    }

    static Collection<Object[]> relationalCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : RELATIONAL_OPERATORS) {
            parameterData.add(new Object[]{operator});
        }
        return parameterData;
    }

    static Collection<Object[]> relationalNullPrimitiveParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : EQUALITY_PRIMITIVE_WRAPPER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }

    static Collection<Object[]> relationalNullCharacterParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (String operator : RELATIONAL_OPERATORS) {
            for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                parameterData.add(new Object[]{operator, nullOnLeft});
            }
        }
        return parameterData;
    }

    static Collection<Object[]> relationalNullBigNumberParams() {
        List<Object[]> parameterData = new ArrayList<>();
        for (Class<?> type : RELATIONAL_BIG_NUMBER_TYPES) {
            for (String operator : RELATIONAL_OPERATORS) {
                for (boolean nullOnLeft : EQUALITY_NULL_ON_LEFT) {
                    parameterData.add(new Object[]{type, operator, nullOnLeft});
                }
            }
        }
        return parameterData;
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("relationalPrimitiveParams")
    void relationalCompareNonNullPrimitives(Class<?> type, String operator) {
        String lowValue = "new " + type.getSimpleName() + "(\"1\")";
        String highValue = "new " + type.getSimpleName() + "(\"2\")";
        executeRelationalComparisons(operator, lowValue, highValue, Set.of());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("relationalBigNumberParams")
    void relationalCompareNonNullBigNumbers(Class<?> type, String operator) {
        String lowValue = "new " + type.getSimpleName() + "(\"1\")";
        String highValue = "new " + type.getSimpleName() + "(\"2\")";
        executeRelationalComparisons(operator, lowValue, highValue, RELATIONAL_IMPORTS);
    }

    @ParameterizedTest(name = "Character {0}")
    @MethodSource("relationalCharacterParams")
    void relationalCompareNonNullCharacter(String operator) {
        executeRelationalComparisons(operator, "'1'", "'2'", Set.of());
    }

    private void executeRelationalComparisons(String operator, String lowValue, String highValue, Set<String> imports) {
        boolean expectedLowVsHigh;
        boolean expectedHighVsLow;
        boolean expectedAtEquality;
        if (">".equals(operator)) {
            expectedLowVsHigh = false; expectedHighVsLow = true; expectedAtEquality = false;
        } else if (">=".equals(operator)) {
            expectedLowVsHigh = false; expectedHighVsLow = true; expectedAtEquality = true;
        } else if ("<".equals(operator)) {
            expectedLowVsHigh = true; expectedHighVsLow = false; expectedAtEquality = false;
        } else if ("<=".equals(operator)) {
            expectedLowVsHigh = true; expectedHighVsLow = false; expectedAtEquality = true;
        } else {
            throw new IllegalStateException("Unexpected operator: " + operator);
        }
        assertRelationalResult(expectedLowVsHigh, lowValue + " " + operator + " " + highValue, imports);
        assertRelationalResult(expectedHighVsLow, highValue + " " + operator + " " + lowValue, imports);
        assertRelationalResult(expectedAtEquality, lowValue + " " + operator + " " + lowValue, imports);
    }

    private void assertRelationalResult(boolean expected, String expression, Set<String> imports) {
        Object result = new MVEL().executeExpression(expression, imports, Map.of());
        assertThat(result).as(expression).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullPrimitiveParams")
    void relationalCompareWithNullPrimitiveWrappers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"1\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, Set.of(), vars);
        assertThat(result).as(expression).isEqualTo(false);
    }

    @ParameterizedTest(name = "Character {0} nullPropertyOnLeft={1}")
    @MethodSource("relationalNullCharacterParams")
    void relationalCompareWithNullCharacter(String operator, boolean nullPropertyOnLeft) {
        String expression = nullPropertyOnLeft
                            ? "charValue " + operator + " 'a'"
                            : "'a' " + operator + " charValue";
        Map<String, Object> vars = new HashMap<>();
        vars.put("charValue", null);
        Object result = new MVEL().executeExpression(expression, Collections.emptySet(), vars);
        assertThat(result).as(expression).isEqualTo(false);
    }

    @ParameterizedTest(name = "{0} {1} nullPropertyOnLeft={2}")
    @MethodSource("relationalNullBigNumberParams")
    void relationalCompareWithNullBigNumbers(Class<?> type, String operator, boolean nullPropertyOnLeft) {
        String propertyName        = getPropertyName(type);
        String instanceValueString = "new " + type.getSimpleName() + "(\"1\")";
        String expression = nullPropertyOnLeft
                            ? propertyName + " " + operator + " " + instanceValueString
                            : instanceValueString + " " + operator + " " + propertyName;
        Map<String, Object> vars = new HashMap<>();
        vars.put(propertyName, null);
        Object result = new MVEL().executeExpression(expression, RELATIONAL_IMPORTS, vars);
        assertThat(result).as(expression).isEqualTo(false);
    }


    // --- shared test map for adapted tests ---

    static Map<String, Object> createTestMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("foo", new Foo());
        map.put("a", null);
        map.put("b", null);
        map.put("c", "cat");
        map.put("BWAH", "");
        map.put("misc", new org.mvel3.MiscTestClass());
        map.put("pi", "3.14");
        map.put("hour", 60);
        map.put("zero", 0);
        map.put("array", new String[]{"", "blip"});
        map.put("order", new org.mvel3.Order());
        map.put("$id", 20);
        map.put("five", 5);
        map.put("testImpl", new org.mvel3.TestInterface() {
            public String getName() { return "FOOBAR!"; }
            public boolean isFoo() { return true; }
        });
        map.put("ipaddr", "10.1.1.2");
        map.put("dt1", new java.util.Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new java.util.Date(System.currentTimeMillis()));
        return map;
    }


    // --- bitwise from ArithmeticAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr1(ExecutionMode mode) {
        assertEval(mode, "2|4", 6);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr2(ExecutionMode mode) {
        assertEval(mode, "(2 | 1) > 0", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOr3(ExecutionMode mode) {
        assertEval(mode, "(2|1) == 3", true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseOrWithVar(ExecutionMode mode) {
        assertEval(mode, "2|five", createTestMap(), 2 | 5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAnd1(ExecutionMode mode) {
        assertEval(mode, "2 & 3", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseAndWithVar(ExecutionMode mode) {
        assertEval(mode, "five & 3", createTestMap(), 5 & 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeft(ExecutionMode mode) {

        assertEval(mode, "2 << 1", 4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftLeftWithVar(ExecutionMode mode) {

        assertEval(mode, "five << 1", createTestMap(), 5 << 1);
    }


    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRight(ExecutionMode mode) {

        assertEval(mode, "256 >> 1", 128);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void shiftRightWithVar(ExecutionMode mode) {

        assertEval(mode, "five >> 1", createTestMap(), 5 >> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRight(ExecutionMode mode) {

        assertEval(mode, "-5 >>> 1", -5 >>> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unsignedShiftRightWithVar(ExecutionMode mode) {

        assertEval(mode, "(five - 10) >>> 1", createTestMap(), -5 >>> 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xor(ExecutionMode mode) {
        assertEval(mode, "1 ^ 2", 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void xorWithVar(ExecutionMode mode) {
        assertEval(mode, "five ^ 2", createTestMap(), 5 ^ 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvert(ExecutionMode mode) {
        assertEval(mode, "~10", ~10);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertParens(ExecutionMode mode) {
        assertEval(mode, "~(10 + 1)", ~(10 + 1));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bitwiseInvertComplex(ExecutionMode mode) {
        assertEval(mode, "~10 + (1 + ~50)", ~10 + (1 + ~50));
    }




    // --- from CoreOperatorsAdaptedTest ---

    @Test
    void booleanModeOnly4() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "hour == (hour + 0)", Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("hour", 60))).isTrue();
    }

    @Test
    void evalToBoolean() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void subtractNoSpace1() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "hour - 1", Integer.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("hour", 60))).isEqualTo(59);
    }

    @Test
    void equalityRegression() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "price == (5 + 5)", Boolean.class, Set.of(), Map.of("price", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("price", 10))).isTrue();
    }

    @Test
    void assignmentRegression() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapBlock(
                "var total = 0; total = total + cheese.price; return total;",
                Integer.class, Set.of(), Map.of("cheese", Type.type(Cheese.class)));
        Cheese cheese = new Cheese("cheddar", 25);
        assertThat(eval.eval(Map.of("cheese", cheese))).isEqualTo(25);
    }

    @Test
    void precedenceOrder() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "5 > 6 && 2 < 1 || 10 > 9", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void randomExpression1() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "var x15 = foo.bar; if (x15 == foo.bar && x15 == foo.bar) { return \"HelloWorld\"; } else { return \"GoodbyeWorld\"; }",
                String.class, Set.of(), Map.of("foo", Type.type(Foo.class)));
        assertThat(eval.eval(Map.of("foo", new Foo()))).isEqualTo("HelloWorld");
    }

    @Test
    void randomExpression9() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var _abc = \"someString\".hashCode(); var _xyz = _abc + 1; return _abc == _xyz;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void randomExpression10() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var _xyz = \"someString\".hashCode(); var _abc = _xyz + 1; return _abc == _xyz;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void booleanEvaluation() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true || false || false", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void booleanEvaluation2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "base.equalityCheck(1, 1) || fun || ackbar", Boolean.class, Set.of(),
                Map.of("base", Type.type(Base.class), "fun", Type.type(Boolean.class), "ackbar", Type.type(Boolean.class)));
        assertThat(eval.eval(Map.of("base", new Base(), "fun", false, "ackbar", false))).isTrue();
    }

    @Test
    void simpleExpression() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "pojo.value != null", Boolean.class, Set.of(), Map.of("pojo", Type.type(PojoStatic.class)));
        assertThat(eval.eval(Map.of("pojo", new PojoStatic("10")))).isTrue();
    }

    @Test
    void incrementInBooleanStatement() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var old = hour; hour = hour + 1; return old < 61 && hour == 61;",
                Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("hour", 60);
        assertThat(eval.eval(vars)).isTrue();
    }

    @Test
    void incrementInBooleanStatement2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "hour = hour + 1; return hour == 61;",
                Boolean.class, Set.of(), Map.of("hour", Type.type(Integer.class)));
        Map<String, Object> vars = new HashMap<>();
        vars.put("hour", 60);
        assertThat(eval.eval(vars)).isTrue();
    }

    @Test
    void isUsedInIf() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var c = \"str\"; if (c instanceof String) { return true; } else { return false; }",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void operatorPrecedenceOrder() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "bean1.successful && bean2.failed || bean1.failed && bean2.successful",
                Boolean.class, Set.of(),
                Map.of("bean1", Type.type(BeanB.class), "bean2", Type.type(BeanB.class)));
        BeanB bean1 = new BeanB(true);
        BeanB bean2 = new BeanB(false);
        assertThat(eval.eval(Map.of("bean1", bean1, "bean2", bean2))).isTrue();
    }

    @Test
    void emptyList() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = new java.util.ArrayList(); return list.isEmpty();",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void returnBoolean() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = new java.util.ArrayList(); return list != null;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void unaryOpNegation1() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "!Boolean.valueOf(true)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void unaryOpNegation2() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "return !vars.containsKey(\"_foozy_\");",
                Boolean.class, Set.of(), Map.of("vars", Type.type(Map.class)));
        assertThat(eval.eval(Map.of("vars", new HashMap<>()))).isTrue();
    }

    @Test
    void jira153() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "!(true)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void multipleNegations() {
        Evaluator<Map<String, Object>, Void, Boolean> eval1 = new MVEL().compileMapExpression("!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval2 = new MVEL().compileMapExpression("!!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval3 = new MVEL().compileMapExpression("!!!false", Boolean.class, Set.of(), Map.of());
        Evaluator<Map<String, Object>, Void, Boolean> eval4 = new MVEL().compileMapExpression("!!!!false", Boolean.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isTrue();
        assertThat(eval2.eval(Map.of())).isFalse();
        assertThat(eval3.eval(Map.of())).isTrue();
        assertThat(eval4.eval(Map.of())).isFalse();
    }

    @Test
    void operatorPrecedenceWithContains() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = [1, 2, 3]; var x = 10; return list.contains(x) || x == 20;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
    }

    @Test
    void strTriangleEqualsEquals() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "t.strLabel == t", Boolean.class, Set.of(),
                Map.of("t", Type.type(OperatorTriangle.class)));
        OperatorTriangle t = new OperatorTriangle();
        assertThat(eval.eval(Map.of("t", t))).isFalse();
    }

    @Test
    void shiftOperator() {
        Evaluator<Map<String, Object>, Void, Long> eval1 = new MVEL().compileMapExpression(
                "1 << 65536L", Long.class, Set.of(), Map.of());
        assertThat(eval1.eval(Map.of())).isEqualTo(1L << 65536L);

        Evaluator<Map<String, Object>, Void, Long> eval2 = new MVEL().compileMapExpression(
                "one << shift", Long.class, Set.of(),
                Map.of("one", Type.type(Integer.class), "shift", Type.type(Long.class)));
        assertThat(eval2.eval(Map.of("one", 1, "shift", 65536L))).isEqualTo(1L << 65536L);
    }

    @Test
    void minusOperatorWithoutSpace() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "col1.length == col2.length - 1", Boolean.class, Set.of(),
                Map.of("col1", Type.type(OperatorColumn.class), "col2", Type.type(OperatorColumn.class)));
        OperatorColumn col1 = new OperatorColumn("x", 0);
        OperatorColumn col2 = new OperatorColumn("x", 0);
        assertThat(eval.eval(Map.of("col1", col1, "col2", col2))).isFalse();
    }

    @Test
    void unaryNegative() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "-value", Integer.class, Set.of(), Map.of("value", Type.type(int.class)));
        assertThat(eval.eval(Map.of("value", 42))).isEqualTo(-42);
    }

    @Test
    void unaryNegativeWithSpace() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                "- value", Integer.class, Set.of(), Map.of("value", Type.type(int.class)));
        assertThat(eval.eval(Map.of("value", 42))).isEqualTo(-42);
    }

    @Test
    void emptyOperatorOnStrings() {
        Evaluator<Map<String, Object>, Void, Boolean> evalNull = new MVEL().compileMapExpression(
                "nullString == null || nullString.trim().isEmpty()", Boolean.class, Set.of(),
                Map.of("nullString", Type.type(String.class)));
        Evaluator<Map<String, Object>, Void, Boolean> evalEmpty = new MVEL().compileMapExpression(
                "emptyString == null || emptyString.trim().isEmpty()", Boolean.class, Set.of(),
                Map.of("emptyString", Type.type(String.class)));
        Evaluator<Map<String, Object>, Void, Boolean> evalBlank = new MVEL().compileMapExpression(
                "blankString == null || blankString.trim().isEmpty()", Boolean.class, Set.of(),
                Map.of("blankString", Type.type(String.class)));
        Evaluator<Map<String, Object>, Void, Boolean> evalNonEmpty = new MVEL().compileMapExpression(
                "nonEmptyString == null || nonEmptyString.trim().isEmpty()", Boolean.class, Set.of(),
                Map.of("nonEmptyString", Type.type(String.class)));

        Map<String, Object> vars = new HashMap<>();
        vars.put("nullString", null);
        vars.put("emptyString", "");
        vars.put("blankString", "   ");
        vars.put("nonEmptyString", "abc");

        assertThat(evalNull.eval(vars)).isTrue();
        assertThat(evalEmpty.eval(vars)).isTrue();
        assertThat(evalBlank.eval(vars)).isTrue();
        assertThat(evalNonEmpty.eval(vars)).isFalse();
    }

    @Test
    void emptyOperatorOnList() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "list == null || list.isEmpty()", Boolean.class, Set.of(),
                Map.of("list", Type.type(List.class)));
        assertThat(eval.eval(Map.of("list", new ArrayList<>()))).isTrue();
    }

    @Test
    void emptyOperatorOnMap() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "map == null || map.isEmpty()", Boolean.class, Set.of(),
                Map.of("map", Type.type(Map.class)));
        assertThat(eval.eval(Map.of("map", new HashMap<>()))).isTrue();
    }

    @Test
    void emptyOperatorOnBoolean() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "b == null || !b", Boolean.class, Set.of(),
                Map.of("b", Type.type(Boolean.class)));

        Map<String, Object> varsNull = new HashMap<>();
        varsNull.put("b", null);
        assertThat(eval.eval(varsNull)).isTrue();
        assertThat(eval.eval(Map.of("b", true))).isFalse();
        assertThat(eval.eval(Map.of("b", false))).isTrue();
    }

    @Test
    void emptyOperatorOnInteger() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "i == null || i == 0", Boolean.class, Set.of(),
                Map.of("i", Type.type(Integer.class)));

        Map<String, Object> varsNull = new HashMap<>();
        varsNull.put("i", null);
        assertThat(eval.eval(varsNull)).isTrue();
        assertThat(eval.eval(Map.of("i", 0))).isTrue();
        assertThat(eval.eval(Map.of("i", 42))).isFalse();
    }

    @Test
    void useVariableFactoryWithArithmeticOperation() {
        checkArithmeticOperation("3 + 4 * i.get()", 43);
        checkArithmeticOperation("2 * 3 + 4 * i.get()", 46);
        checkArithmeticOperation("1 + 2 * 3 + i.get()", 17);
        checkArithmeticOperation("2 * 3 + 4 * i.get()", 46);
        checkArithmeticOperation("1 + 2 * 3 + 4 * i.get()", 47);
        checkArithmeticOperation("1 + 2 * 3 + i.get() * 4", 47);
        checkArithmeticOperation("1 + 2 * 3 + i.get() + 4", 21);
        checkArithmeticOperation("4 * i.get() + 5", 45);
        checkArithmeticOperation("3 + 4 * i.get() + 5", 48);
        checkArithmeticOperation("2 * 3 + 4 * i.get() + 5", 51);
        checkArithmeticOperation("1 + 2 * 3 + 4 * i.get() + 5", 52);
        checkArithmeticOperation("1 + 2 * 3 + 4 * i.get() * 5", 207);
        checkArithmeticOperation("i.get() + 1 + 2 * 3 + 4 * i.get()", 57);
    }

    private void checkArithmeticOperation(String expression, int expectedResult) {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapExpression(
                expression, Integer.class, Set.of(), Map.of("i", Type.type(AtomicInteger.class)));
        AtomicInteger i = new AtomicInteger(10);
        assertThat(eval.eval(Map.of("i", i))).isEqualTo(expectedResult);
    }

    public static class BeanB {
        private boolean successful;

        public BeanB(boolean successful) {
            this.successful = successful;
        }

        public boolean isSuccessful() {
            return successful;
        }

        public boolean isFailed() {
            return !successful;
        }
    }

    public static class OperatorTriangle {
        private String strLabel = "Triangle";

        public String getStrLabel() {
            return strLabel;
        }

        public void setStrLabel(String strLabel) {
            this.strLabel = strLabel;
        }
    }

    public static class PojoStatic {
        private String value;

        public PojoStatic(String value) {
            this.value = value;
        }

        public PojoStatic() {
        }

        public String getValue() {
            return value;
        }

        public void setValue(String string) {
            this.value = string;
        }
    }

    public static class OperatorColumn {
        private String name;
        private int length;

        public OperatorColumn(String name, int length) {
            this.name = name;
            this.length = length;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getLength() {
            return length;
        }

        public void setLength(int length) {
            this.length = length;
        }
    }


// --- from CoreMiscAdaptedTest ---

    @Test
    void parsingStability1() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "order.number == 1 || order.number == (1 + 1) || order.number == $id",
                Boolean.class, Set.of(),
                Map.of("order", Type.type(MiscOrder.class), "$id", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("order", new MiscOrder(), "$id", 20))).isTrue();
    }

    @Test
    void instanceofOnInnerClass() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "value instanceof MiscARef", Boolean.class,
                Set.of(MiscARef.class.getCanonicalName()),
                Map.of("value", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("value", new MiscARef()))).isTrue();
    }

    @Test
    void instanceofWithPackageImport() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "value instanceof OperatorTest", Boolean.class,
                Set.of(OperatorTest.class.getCanonicalName()),
                Map.of("value", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("value", new OperatorTest()))).isTrue();
    }

    @Test
    void instanceofWithPackageImportAndInnerClass() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "value instanceof MiscARef", Boolean.class,
                Set.of(MiscARef.class.getCanonicalName()),
                Map.of("value", Type.type(Object.class)));
        assertThat(eval.eval(Map.of("value", new MiscARef()))).isTrue();
    }

    @Test
    void compilerExceptionFormatting() {
        assertThatThrownBy(() -> new MVEL().executeExpression("\n2x * 3\n", Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

// --- from CoreRegressionAdaptedTest ---

    @Test
    void jIRA167() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "bean.property1 == null ? bean.isProperty2() : bean.isProperty3()",
                Object.class, Set.of(), Map.of("bean", Type.type(Beano.class)));
        assertThat(eval.eval(Map.of("bean", new Beano()))).isEqualTo(true);
    }

    @Test
    void jIRA167b() {
        Evaluator<Map<String, Object>, Void, Object> eval = new MVEL().compileMapExpression(
                "current.parent == null ? node.isServer() : (node == current.parent)",
                Object.class, Set.of(),
                Map.of("current", Type.type(JIRA167Step.class), "node", Type.type(JIRA167Node.class)));
        assertThat(eval.eval(Map.of("current", new JIRA167Step(), "node", new JIRA167Node()))).isEqualTo(true);
    }

    @Test
    void jIRA167c() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "true ? true : (false)", Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isTrue();
    }

    @Test
    void jIRA209() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("bal", new BigDecimal("999.99"));

        String[][] testCases = {
                {"bal > 200 || bal < 100", "true"},
                {"bal < 100 && bal > 200", "false"},
                {"bal > 200 && bal < 100", "false"},
                };

        for (String[] tc : testCases) {
            String  expr     = tc[0];
            boolean expected = Boolean.parseBoolean(tc[1]);
            Evaluator<Map<String, Object>, Void, Boolean> e = new MVEL().compileMapExpression(
                    expr, Boolean.class, Set.of("java.math.BigDecimal"),
                    Map.of("bal", Type.type(BigDecimal.class)));
            assertThat(e.eval(vars))
                    .as("expression did not evaluate correctly: " + expr)
                    .isEqualTo(expected);
        }
    }

    @Test
    void mVEL224() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapExpression(
                "(pin == 1)", Boolean.class, Set.of(), Map.of("pin", Type.type(Integer.class)));
        assertThat(eval.eval(Map.of("pin", 1))).isTrue();
    }

// --- from FailureAdaptedTest ---

    @Test
    void shouldFail() {
        assertThatThrownBy(() -> new MVEL().executeExpression("i = 0; i < 99 dksadlka", Set.of(), new HashMap<>()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void shouldFail2() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("i = 0; i < 99 dksadlka", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void shouldFail4() {
        assertThatThrownBy(() -> new MVEL().executeExpression("hour zzz", Set.of(), Map.of("hour", 60)))
                .isInstanceOf(Exception.class);
    }

    @Test
    void shouldFailCleanly() {
        assertThatThrownBy(() -> new MVEL().executeExpression("6:f-\t\n" +
                                                              "r:wsGbL%X5&wb<C.8n(\n" +
                                                              "1X-;zUX-L<%<TG)S#z1fh69:tn`#eH9XneL8XFIB94-z*XzQ-RPhX{&bbp{fLDe@`3<-\tZp9_k*Xo\tDy36t15XX>-75EArR]6`**<kw}P<FpD-+XA-<+K!\n" +
                                                              "Rb9n)zA-<L9pIIbHb?!b-bO%n<zLFqzbmm-n#~-zL`5Fq_PYD+9`NPt4Tnt\tvT-L[d\n" +
                                                              "<b<9l9XV9-9 X9h7#9Ln?FnnLXLkg5<V-Z%bb-n&Et<B-X[n\"jbvg&@b{X0?*9eC{%zU\n" +
                                                              "L\t{RPX\tbwhY&L`z<`Oh`<8pH\n" +
                                                              "b:y:#H-;&,PzXw\ttHicFbs", Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

// --- inner classes from CoreMiscAdaptedTest ---

    public static class MiscOrder {
        private int number = 20;

        public int getNumber()            {return number;}

        public void setNumber(int number) {this.number = number;}
    }

    public static class MiscARef {
        public static int getSize(String s) {return 0;}
    }

// --- inner classes from CoreRegressionAdaptedTest ---

    public static class Beano {
        public String getProperty1() {return null;}

        public boolean isProperty2() {return true;}

        public boolean isProperty3() {return false;}
    }

    public static class JIRA167Step {
        public String getParent() {return null;}
    }

    public static class JIRA167Node {
        public boolean isServer() {return true;}
    }

}
