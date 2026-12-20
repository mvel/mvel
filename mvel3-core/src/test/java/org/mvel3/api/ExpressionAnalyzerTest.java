package org.mvel3.api;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.util.ExpressionAnalyzer;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.Order;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.SampleBean;
import org.mvel3.test.res.StaticTestMethods;
import org.mvel3.Type;
import org.mvel3.test.res.Base;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpressionAnalyzerTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    private static Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add("java.text.SimpleDateFormat");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(Cheese.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        imports.add(SampleBean.class.getCanonicalName());
        return imports;
    }

    private static Set<String> getStaticImports() {
        Set<String> imports = new HashSet<>();
        imports.add(StaticTestMethods.class.getCanonicalName() + ".getList");
        imports.add(StaticTestMethods.class.getCanonicalName() + ".throwException");
        return imports;
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileBlock(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).block(expression).imports(getImports()).compile();
    }

    private static Evaluator<Map<String, Object>, Void, Object> compileExpression(String expression, Declaration<?>... declarations) {
        return MVEL.map(declarations).out(Type.OBJECT).expression(expression).imports(getImports()).compile();
    }

    @Test
    void varInputs() {
        Evaluator<?, ?, ?> evaluator = compileBlock(
                "String bleh = foo; twa = bleh; return twa;",
                Declaration.of("foo", String.class),
                Declaration.of("twa", String.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).contains("foo", "twa");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("bleh");
    }

    @Test
    void analyzer() {
        Evaluator<?, ?, ?> evaluator = compileExpression("order.number == 10",
                Declaration.of("order", Order.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).containsExactly("order");
    }

    @Test
    void analysisCompile() {
        Evaluator<?, ?, ?> evaluator = compileBlock("foo.aValue = \"bar\"; return foo;",
                Declaration.of("foo", Foo.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).containsExactly("foo");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).isEmpty();
    }

    @Test
    void multiVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var a = 0; var b = 0; var c = 0; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void varDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var a = 0; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactly("a");
    }

    @Test
    void multiTypeVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"\"; String b = \"\"; String c = \"\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void multiTypeVarDeclr2() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"foo\"; String b = \"baz\"; String c = \"bar\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void typeVarDeclr() {
        Evaluator<?, ?, ?> evaluator = compileBlock("String a = \"\"; return a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).containsExactly("a");
    }

    @Test
    void returnType1() {
        Evaluator<?, ?, ?> evaluator = compileExpression("100.5");

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void returnType2() {
        Evaluator<?, ?, ?> evaluator = compileExpression("1");

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void egressType1() {
        Evaluator<?, ?, ?> evaluator = compileExpression("foo != null",
                Declaration.of("foo", Foo.class));

        assertThat(ExpressionAnalyzer.getReturnType(evaluator)).isEqualTo(Object.class);
    }

    @Test
    void getCorrectInputs() {
        Evaluator<?, ?, ?> evaluator = compileBlock("total = total + cheese.price; return total;",
                Declaration.of("total", int.class),
                Declaration.of("cheese", Cheese.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).contains("total", "cheese");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).isEmpty();
    }

    @Test
    void determineRequiredInputsInConstructor() {
        Evaluator<?, ?, ?> evaluator = compileBlock("Foo f = new Foo(); return f;",
                Declaration.of("bar", Bar.class));

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).doesNotContain("bar");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("f");
    }

    @Test
    void strictTypingCompilation4Metadata() {
        Evaluator<?, ?, ?> evaluator = compileBlock("var x_a = new Foo(); return x_a;");

        Set<String> declared = ExpressionAnalyzer.getDeclaredVariables(evaluator);
        assertThat(declared).contains("x_a");
    }

    @Test
    void staticMethodsInInputsBug() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(new Declaration[0]).out(Type.OBJECT)
                        .expression("getList(java.util.Formatter.class)")
                        .imports(getImports())
                        .staticImports(getStaticImports())
                        .compile();

        List<?> list = (List<?>) evaluator.eval(new HashMap<>());
        assertThat(list.get(0)).isEqualTo(java.util.Formatter.class);

        Set<String> inputs = ExpressionAnalyzer.getInputs(evaluator);
        assertThat(inputs).isEmpty();
    }

    @Test
    void staticMethodCallThrowsException() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                MVEL.map(new Declaration[0]).out(Type.OBJECT)
                        .expression("throwException()")
                        .imports(getImports())
                        .staticImports(getStaticImports())
                        .compile();

        assertThatThrownBy(() -> evaluator.eval(new HashMap<>()))
                .isInstanceOf(RuntimeException.class);
    }
}
