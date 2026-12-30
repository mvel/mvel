package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Theme: an employee management system — defining employees, computing
 * salaries, tracking departments. Each test demonstrates a REPL capability
 * through a scenario a user would encounter.
 */
class ReplSessionTest {

    private ReplSession session;

    @BeforeEach
    void setUp() {
        session = new ReplSession();
    }

    // --- Expression evaluation ---

    @Test
    void submitExpression_returnsResult() {
        var result = session.submit("1 + 2");
        assertThat(result.snippet().value()).isEqualTo(3);
        assertThat(result.snippet().id().name()).isEqualTo("$1");
        assertThat(result.snippet().kind()).isEqualTo(SnippetKind.EXPRESSION);
    }

    @Test
    void submitStringExpression() {
        var result = session.submit("\"hello\".toUpperCase()");
        assertThat(result.snippet().value()).isEqualTo("HELLO");
    }

    @Test
    void autoIdIncrements() {
        session.submit("1");
        session.submit("2");
        var result = session.submit("3");
        assertThat(result.snippet().id().name()).isEqualTo("$3");
    }

    // --- Variable persistence ---

    @Test
    void submitVariable_persistsAcrossSnippets() {
        session.submit("var baseSalary = 50000;");
        var result = session.submit("baseSalary * 2");
        assertThat(result.snippet().value()).isEqualTo(100000);
    }

    @Test
    void multipleVariables_allPersist() {
        session.submit("var base = 50000;");
        session.submit("var bonus = 10000;");
        session.submit("var tax = 0.3;");
        var result = session.submit("(base + bonus) * (1 - tax)");
        assertThat((double) result.snippet().value()).isEqualTo(42000.0);
    }

    @Test
    void variableRedefinition_shadowsOldValue() {
        session.submit("var headcount = 100;");
        session.submit("var headcount = 200;");
        var result = session.submit("headcount");
        assertThat(result.snippet().value()).isEqualTo(200);
    }

    @Test
    void typedVariableDeclaration() {
        session.submit("String dept = \"Engineering\";");
        var result = session.submit("dept");
        assertThat(result.snippet().value()).isEqualTo("Engineering");
    }

    // --- Imports ---

    @Test
    void submitImport_availableToLaterSnippets() {
        session.submit("import java.util.ArrayList;");
        var result = session.submit("new ArrayList()");
        assertThat(result.snippet().value()).isInstanceOf(java.util.ArrayList.class);
    }

    @Test
    void multipleImports_accumulate() {
        session.submit("import java.util.ArrayList;");
        session.submit("import java.util.HashMap;");
        var result = session.submit("new HashMap()");
        assertThat(result.snippet().value()).isInstanceOf(java.util.HashMap.class);
    }

    // --- Class declarations ---

    @Test
    void submitClass_usableInSubsequentExpressions() {
        session.submit("class Employee { String name; int salary; }");
        var result = session.submit("new Employee()");
        assertThat(result.snippet().value()).isNotNull();
    }

    @Test
    void classWithMethods() {
        session.submit("class Calculator { int add(int a, int b) { return a + b; } }");
        session.submit("var calc = new Calculator();");
        var result = session.submit("calc.add(20, 22)");
        assertThat(result.snippet().value()).isEqualTo(42);
    }

    // --- Statements ---

    @Test
    void submitStatement_executesAndPersistsVariables() {
        session.submit("var output = \"executed\";");
        assertThat(session.variables()).containsKey("output");
        assertThat(session.variables().get("output")).isEqualTo("executed");
    }

    // --- Removal and impact ---

    @Test
    void removeVariable() {
        session.submit("var x = 42;");
        var impact = session.remove(new SnippetId("x"));
        assertThat(session.snippets().stream()
            .anyMatch(s -> s.id().name().equals("x"))).isFalse();
    }

    // --- Reset ---

    @Test
    void reset_clearsAllState() {
        session.submit("var x = 42;");
        session.submit("import java.time.LocalDate;");
        session.reset();
        assertThat(session.variables()).isEmpty();
        assertThat(session.snippets()).isEmpty();
        assertThat(session.imports()).containsExactlyInAnyOrder(
            "java.util.*", "java.lang.*");
    }

    // --- Error handling ---

    @Test
    void parseError_throwsReplException() {
        assertThatThrownBy(() -> session.submit("class {"))
            .isInstanceOf(ReplException.class);
    }

    @Test
    void runtimeError_throwsReplException() {
        session.submit("var x = 10;");
        assertThatThrownBy(() -> session.submit("x / 0"))
            .isInstanceOf(ReplException.class);
    }

    @Test
    void emptyInput_throwsReplException() {
        assertThatThrownBy(() -> session.submit(""))
            .isInstanceOf(ReplException.class);
    }

    @Test
    void undefinedVariable_throwsReplException() {
        assertThatThrownBy(() -> session.submit("unknownVar + 1"))
            .isInstanceOf(ReplException.class);
    }

    // --- Session continuity after errors ---

    @Test
    void sessionContinuesAfterError() {
        session.submit("var good = 42;");
        try {
            session.submit("bad / 0");
        } catch (ReplException ignored) {}
        var result = session.submit("good + 1");
        assertThat(result.snippet().value()).isEqualTo(43);
    }

    @Test
    void sessionContinuesAfterParseError() {
        session.submit("var x = 1;");
        try {
            session.submit("class {");
        } catch (ReplException ignored) {}
        var result = session.submit("x + 10");
        assertThat(result.snippet().value()).isEqualTo(11);
    }

    // --- Snippet listing ---

    @Test
    void snippetsListAllInOrder() {
        session.submit("var a = 1;");
        session.submit("var b = 2;");
        session.submit("a + b");
        assertThat(session.snippets()).hasSize(3);
        assertThat(session.snippets()).extracting(s -> s.id().name())
            .containsExactly("a", "b", "$1");
    }

    // --- Stress: rapid submissions ---

    @Test
    void rapidSubmissions_noStateCorruption() {
        for (int i = 0; i < 50; i++) {
            session.submit("var v" + i + " = " + i + ";");
        }
        assertThat(session.variables()).hasSize(50);
        var result = session.submit("v0 + v49");
        assertThat(result.snippet().value()).isEqualTo(49);
    }

    @Test
    void rapidSubmitAndReset_cycles() {
        for (int cycle = 0; cycle < 10; cycle++) {
            session.submit("var x = " + cycle + ";");
            session.submit("x * 2");
            session.reset();
        }
        assertThat(session.variables()).isEmpty();
        assertThat(session.snippets()).isEmpty();
    }
}
