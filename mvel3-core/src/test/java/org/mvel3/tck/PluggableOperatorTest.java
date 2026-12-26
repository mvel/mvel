package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Foo;
import org.mvel3.test.res.Order;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.TestInterface;
import org.mvel3.test.res.operators.ContainsOperatorFixture;
import org.mvel3.test.res.operators.ImperfectContainsOperator;
import org.mvel3.test.res.operators.ImperfectEqualsOperator;
import org.mvel3.test.res.operators.InstanceStrsimOperator;
import org.mvel3.test.res.operators.ManagedStrsimOperator;
import org.mvel3.test.res.operators.MultiArgStrsimOperator;
import org.mvel3.test.res.operators.StaticStrsimOperator;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.ArgCollector;
import org.mvel3.test.res.operators.AfterOperator;
import org.mvel3.test.res.operators.AfterTemporalOperator;
import org.mvel3.test.res.operators.BeforeOperator;
import org.mvel3.test.res.operators.ContainsOperator;
import org.mvel3.test.res.operators.EndsWithOperator;
import org.mvel3.test.res.operators.IncludesOperator;
import org.mvel3.test.res.operators.MatchesOperator;
import org.mvel3.test.res.operators.StartsWithOperator;
import org.mvel3.test.res.operators.StrLengthOperator;
import org.mvel3.test.res.operators.StrOperator;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

public class PluggableOperatorTest implements DualModeTest {


    @BeforeAll
    static void enableAntlrParser() {
    }


    private static Set<String> getOperatorTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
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
                    .addOperator(ContainsOperatorFixture.class)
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
                    .addOperator(StaticStrsimOperator.class)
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
                    .addOperator(MultiArgStrsimOperator.class)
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
                    .addOperator(InstanceStrsimOperator.class)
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
                    .addOperator(InstanceStrsimOperator.class)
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
                    .addOperator(ContainsOperatorFixture.class)
                    .addOperator(ImperfectContainsOperator.class)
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
                    .addOperator(ImperfectEqualsOperator.class)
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
        registry.register(ManagedStrsimOperator.class);
        registry.registerInstance("msim", new ManagedStrsimOperator("exact"));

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


    @Test
    void managedOperatorInsideLambda() {
        // the lambda reads the operator from a field of the evaluator, so it captures "this"
        Map<String, Type<?>> types = new HashMap<>();
        types.put("names", Type.type(List.class, "<String>"));
        types.put("b", Type.type(String.class));

        org.mvel3.operator.OperatorRegistry registry = new org.mvel3.operator.OperatorRegistry();
        registry.register(ManagedStrsimOperator.class);
        registry.registerInstance("msim", new ManagedStrsimOperator("exact"));

        Evaluator<Map<String, Object>, Void, List> evaluator =
                MVEL.<Object>map(Declaration.from(types))
                    .<List>out(List.class)
                    .expression("names.stream().map(n -> n msim(0.5) b).toList()")
                    .imports(getOperatorTestImports())
                    .operatorRegistry(registry)
                    .compile();

        assertThat(evaluator.eval(Map.of("names", List.of("hello", "world"), "b", "hello"))).isEqualTo(List.of(1.0, 0.0));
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
                    .addOperator(AfterOperator.class)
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
                    .addOperator(BeforeOperator.class)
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
                    .addOperator(AfterOperator.class)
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
                    .addOperator(AfterOperator.class)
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
                    .addOperator(MatchesOperator.class)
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
                    .addOperator(ContainsOperator.class)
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
                    .addOperator(ContainsOperator.class)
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
                    .addOperator(StartsWithOperator.class)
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
                    .addOperator(EndsWithOperator.class)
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
                    .addOperator(StrLengthOperator.class)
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
                    .addOperator(StrOperator.class)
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
                    .addOperator(StrOperator.class)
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
                    .addOperator(StrOperator.class)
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
                    .addOperator(IncludesOperator.class)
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
                    .addOperator(StartsWithOperator.class)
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
                    .addOperator(AfterOperator.class)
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
                    .addOperator(AfterTemporalOperator.class)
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
    void chor() {
        assertThat(evalWithComparisonTestMap("a != null ? a : (b != null ? b : c)")).isEqualTo("cat");
    }


    @Test
    void chorWithLiteral() {
        assertThat(evalWithComparisonTestMap("a != null ? a : \"fubar\"")).isEqualTo("fubar");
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



    // --- shared test map for adapted tests ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }


    @Test
    void operatorPrecedenceWithContains() {
        Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
                "var list = [1, 2, 3]; var x = 10; return list.contains(x) || x == 20;",
                Boolean.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isFalse();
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
        map.put("misc", new ArgCollector());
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
        map.put("dt1", new java.util.Date(System.currentTimeMillis() - 100000));
        map.put("dt2", new java.util.Date(System.currentTimeMillis()));
        map.put("list", new java.util.ArrayList<>(java.util.List.of("Happy!")));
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
}
