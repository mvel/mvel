package org.mvel3.runner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.script.Bindings;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import java.io.StringReader;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MvelScriptEngineTest {

    private ScriptEngine engine;

    @BeforeEach
    void setUp() {
        engine = new MvelScriptEngineFactory().getScriptEngine();
    }

    @Nested
    class ExpressionEvaluation {

        @Test
        void arithmeticExpression() throws ScriptException {
            assertThat(engine.eval("1 + 2")).isEqualTo(3);
        }

        @Test
        void stringConcatenation() throws ScriptException {
            assertThat(engine.eval("\"hello\" + \" \" + \"world\"")).isEqualTo("hello world");
        }

        @Test
        void booleanExpression() throws ScriptException {
            assertThat(engine.eval("10 > 5")).isEqualTo(true);
        }

        @Test
        void nullLiteral() throws ScriptException {
            assertThat(engine.eval("null")).isNull();
        }
    }

    @Nested
    class BindingsSupport {

        @Test
        void variableFromEngineScope() throws ScriptException {
            engine.put("temperature", 72);
            assertThat(engine.eval("temperature * 2")).isEqualTo(144);
        }

        @Test
        void variableFromExplicitBindings() throws ScriptException {
            Bindings bindings = engine.createBindings();
            bindings.put("price", 19.99);
            bindings.put("quantity", 3);
            assertThat(engine.eval("price * quantity", bindings)).isEqualTo(59.97);
        }

        @Test
        void stringVariable() throws ScriptException {
            engine.put("name", "MVEL");
            assertThat(engine.eval("\"Hello, \" + name")).isEqualTo("Hello, MVEL");
        }

        @Test
        void nonPublicCollectionTypeResolvesToInterface() throws ScriptException {
            engine.put("event", Map.of("source", "aws.ec2"));
            assertThat(engine.eval("event")).isEqualTo(Map.of("source", "aws.ec2"));
        }

        @Test
        void nonPublicListTypeResolvesToInterface() throws ScriptException {
            engine.put("items", java.util.List.of("a", "b", "c"));
            assertThat(engine.eval("items")).isEqualTo(java.util.List.of("a", "b", "c"));
        }

        @Test
        void nonPublicSetTypeResolvesToInterface() throws ScriptException {
            engine.put("tags", java.util.Set.of("x", "y"));
            assertThat(engine.eval("tags")).isEqualTo(java.util.Set.of("x", "y"));
        }

    }

    @Nested
    class StatementBlocks {

        @Test
        void multiStatementBlockReturnsLastValue() throws ScriptException {
            assertThat(engine.eval("var x = 10; var y = 20; x + y;")).isEqualTo(30);
        }

        @Test
        void blockWithBindings() throws ScriptException {
            engine.put("base", 100);
            assertThat(engine.eval("var tax = base * 0.1; base + tax;")).isEqualTo(110.0);
        }
    }

    @Nested
    class ReaderEvaluation {

        @Test
        void evalFromReader() throws ScriptException {
            assertThat(engine.eval(new StringReader("42 + 8"))).isEqualTo(50);
        }

        @Test
        void readerWithBindings() throws ScriptException {
            engine.put("radius", 5.0);
            var result = engine.eval(new StringReader("3.14159 * radius * radius"));
            assertThat(((Number) result).doubleValue())
                    .isCloseTo(78.53975, org.assertj.core.data.Offset.offset(0.001));
        }

        @Test
        void readerWithClassDeclarationCompilesAndExecutes() throws ScriptException {
            String script = """
                    class Adder {
                        public static void main(String[] args) {
                            System.out.println(3 + 4);
                        }
                    }
                    """;
            engine.eval(new StringReader(script));
        }
    }

    @Nested
    class ErrorHandling {

        @Test
        void syntaxErrorThrowsScriptException() {
            assertThatThrownBy(() -> engine.eval("@@@invalid@@@"))
                    .isInstanceOf(ScriptException.class);
        }
    }

    @Nested
    class SpiIntegration {

        @Test
        void evalViaSpiDiscoveredEngine() throws ScriptException {
            ScriptEngine spiEngine = new ScriptEngineManager().getEngineByName("mvel3");
            assertThat(spiEngine).isNotNull();
            assertThat(spiEngine.eval("2 * 21")).isEqualTo(42);
        }
    }

    @Nested
    class MatchExpression {

        @Test
        void matchExpressionMatchesEvent() throws ScriptException {
            engine.put("event", Map.of("source", "aws.ec2"));
            assertThat(engine.eval("match(event) { { source: \"aws.ec2\" } }")).isEqualTo(true);
        }

        @Test
        void matchExpressionNonMatchReturnsFalse() throws ScriptException {
            engine.put("event", Map.of("source", "azure.vm"));
            assertThat(engine.eval("match(event) { { source: \"aws.ec2\" } }")).isEqualTo(false);
        }

        @Test
        void matchExpressionWithNestedFields() throws ScriptException {
            engine.put("event", Map.of("source", "aws.ec2", "detail", Map.of("state", "running")));
            assertThat(engine.eval("match(event) { { source: \"aws.ec2\", detail: { state: \"running\" } } }")).isEqualTo(true);
        }

        @Test
        void matchExpressionInTernary() throws ScriptException {
            engine.put("event", Map.of("source", "aws.ec2"));
            assertThat(engine.eval("match(event) { { source: \"aws.ec2\" } } ? \"matched\" : \"no\"")).isEqualTo("matched");
        }
    }

}
