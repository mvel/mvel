package org.mvel3.api;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mvel3.ClassFilter;
import org.mvel3.ClassManager;
import org.mvel3.Evaluator;
import org.mvel3.Foo;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.transpiler.context.Declaration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ComprehensiveAPITest {

    // ================================================================
    // Map context — variables from Map<String, Object>
    // ================================================================

    @Nested
    class MapContext {

        @Test
        void simpleExpression() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("x + 1")
                    .compile();
            assertThat(eval.eval(Map.of("x", 5))).isEqualTo(6);
        }

        @Test
        void multipleVariables() {
            var eval = MVEL.<Object>map()
                    .var("a", Integer.class)
                    .var("b", Integer.class)
                    .<Object>out(Object.class)
                    .expression("a * b")
                    .compile();
            assertThat(eval.eval(Map.of("a", 7, "b", 6))).isEqualTo(42);
        }

        @Test
        void blockWithStatements() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .block("int y = x * 2; return y + 1;")
                    .compile();
            assertThat(eval.eval(Map.of("x", 10))).isEqualTo(21);
        }

        @Test
        void stringExpression() {
            var eval = MVEL.<Object>map()
                    .var("name", String.class)
                    .<Object>out(Object.class)
                    .expression("\"Hello \" + name")
                    .compile();
            assertThat(eval.eval(Map.of("name", "MVEL"))).isEqualTo("Hello MVEL");
        }

        @Test
        void withDeclarationArray() {
            var eval = MVEL.map(
                            Declaration.of("x", Integer.class),
                            Declaration.of("y", Integer.class))
                    .<Object>out(Object.class)
                    .expression("x + y")
                    .compile();
            assertThat(eval.eval(Map.of("x", 3, "y", 4))).isEqualTo(7);
        }

        @Test
        void withTypesBuilder() {
            var eval = MVEL.map(
                            MVELBuilder.TypesBuilder.add("x", Integer.class)
                                    .add("y", Integer.class))
                    .<Object>out(Object.class)
                    .expression("x - y")
                    .compile();
            assertThat(eval.eval(Map.of("x", 10, "y", 3))).isEqualTo(7);
        }
    }

    // ================================================================
    // List context — variables by positional index
    // ================================================================

    @Nested
    class ListContext {

        @Test
        void simpleExpression() {
            var eval = MVEL.list(Declaration.of("x", Integer.class))
                    .<Object>out(Object.class)
                    .expression("x + 1")
                    .compile();
            List<Object> input = new ArrayList<>();
            input.add(5);
            assertThat(eval.eval(input)).isEqualTo(6);
        }

        @Test
        void multipleVariables() {
            var eval = MVEL.list(
                            Declaration.of("a", Integer.class),
                            Declaration.of("b", Integer.class))
                    .<Object>out(Object.class)
                    .expression("a + b")
                    .compile();
            List<Object> input = new ArrayList<>();
            input.add(10);
            input.add(20);
            assertThat(eval.eval(input)).isEqualTo(30);
        }
    }

    // ================================================================
    // POJO context — variables via getter methods
    // ================================================================

    @Nested
    class PojoContext {

        @Test
        void propertyAccess() {
            var eval = MVEL.pojo(Foo.class,
                            Declaration.of("name", String.class))
                    .<Object>out(Object.class)
                    .expression("name")
                    .compile();
            Foo foo = new Foo();
            foo.setName("test");
            assertThat(eval.eval(foo)).isEqualTo("test");
        }

        @Test
        void methodCall() {
            var eval = MVEL.pojo(Foo.class,
                            Declaration.of("name", String.class))
                    .<Object>out(Object.class)
                    .expression("name.length()")
                    .compile();
            Foo foo = new Foo();
            foo.setName("hello");
            assertThat(eval.eval(foo)).isEqualTo(5);
        }

        @Test
        void booleanExpression() {
            var eval = MVEL.pojo(Foo.class,
                            Declaration.of("countTest", int.class))
                    .<Boolean>out(Boolean.class)
                    .expression("countTest > 10")
                    .compile();
            Foo foo = new Foo();
            foo.setCountTest(15);
            assertThat(eval.eval(foo)).isTrue();
        }
    }

    // ================================================================
    // Interpreted vs compiled mode
    // ================================================================

    @Nested
    class ExecutionModes {

        @Test
        void compiledMode() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("x + 1")
                    .compile(Mode.COMPILED);
            assertThat(eval.eval(Map.of("x", 5))).isEqualTo(6);
        }

        @Test
        void interpretedMode() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("x + 1")
                    .compile(Mode.INTERPRETED);
            assertThat(eval.eval(Map.of("x", 5))).isEqualTo(6);
        }
    }

    // ================================================================
    // Default imports — java.util.* and java.lang.* available
    // ================================================================

    @Nested
    class DefaultImports {

        @Test
        void javaUtilAvailable() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("new ArrayList()")
                    .compile();
            assertThat(eval.eval(Map.of("x", 1))).isInstanceOf(ArrayList.class);
        }

        @Test
        void javaLangAvailable() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("Integer.valueOf(42)")
                    .compile();
            assertThat(eval.eval(Map.of("x", 1))).isEqualTo(42);
        }
    }

    // ================================================================
    // Type.of() factory
    // ================================================================

    @Nested
    class TypeOfFactory {

        @Test
        void singleTypeParam() {
            Type<List> t = Type.of(List.class, String.class);
            assertThat(t.getGenerics()).isEqualTo("<java.lang.String>");
        }

        @Test
        void twoTypeParams() {
            Type<Map> t = Type.of(Map.class, String.class, Integer.class);
            assertThat(t.getGenerics()).isEqualTo("<java.lang.String, java.lang.Integer>");
        }

        @Test
        void mixedClassAndString() {
            Type<Map> t = Type.of(Map.class, String.class, "List<Foo>");
            assertThat(t.getGenerics()).isEqualTo("<java.lang.String, List<Foo>>");
        }

        @Test
        void noParams() {
            Type<String> t = Type.of(String.class);
            assertThat(t.getGenerics()).isEmpty();
        }
    }

    // ================================================================
    // ClassFilter — restrict accessible classes
    // ================================================================

    @Nested
    class ClassFiltering {

        @Test
        void blocklistPreventsAccess() {
            assertThatThrownBy(() ->
                    MVEL.<Object>map()
                            .var("x", Integer.class)
                            .<Object>out(Object.class)
                            .expression("Runtime.getRuntime()")
                            .classFilter(ClassFilter.blocklist(Runtime.class))
                            .compile()
            ).hasMessageContaining("Runtime");
        }

        @Test
        void safePresetBlocksDangerousClasses() {
            assertThatThrownBy(() ->
                    MVEL.<Object>map()
                            .var("x", Integer.class)
                            .<Object>out(Object.class)
                            .expression("Runtime.getRuntime()")
                            .classFilter(ClassFilter.SAFE_PRESET)
                            .compile()
            ).hasMessageContaining("Runtime");
        }
    }

    // ================================================================
    // Error cases — actionable messages
    // ================================================================

    @Nested
    class ErrorMessages {

        @Test
        void wrongEvalMethodThrowsUnsupported() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("x")
                    .compile();
            assertThatThrownBy(() -> eval.eval(Map.of("x", 1), null))
                    .isInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("eval(context, with)");
        }

        @Test
        void evalWithOnMapEvaluatorThrows() {
            var eval = MVEL.<Object>map()
                    .var("x", Integer.class)
                    .<Object>out(Object.class)
                    .expression("x")
                    .compile();
            assertThatThrownBy(() -> eval.evalWith(null))
                    .isInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("evalWith");
        }

        @Test
        void primitiveOutputTypeThrows() {
            assertThatThrownBy(() ->
                    MVEL.<Object>map()
                            .var("x", Integer.class)
                            .out(int.class)
                            .expression("x")
            ).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("primitive")
                    .hasMessageContaining("boxed");
        }
    }

    // ================================================================
    // Quick eval — MVEL.eval() shorthand
    // ================================================================

    @Nested
    class QuickEval {

        @Test
        void evalWithVars() {
            assertThat(MVEL.eval("x + y", Map.of("x", 10, "y", 20))).isEqualTo(30);
        }

        @Test
        void evalTernary() {
            assertThat(MVEL.eval("x > 5 ? \"big\" : \"small\"", Map.of("x", 10))).isEqualTo("big");
        }
    }
}
