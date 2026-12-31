package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the REPL session engine. Each test demonstrates
 * a complete workflow a user would follow.
 *
 * Theme: an employee management system — defining employees, computing
 * salaries, tracking departments, running reports.
 */
class ReplIntegrationTest {

    private ReplSession session;

    @BeforeEach
    void setUp() {
        session = new ReplSession();
    }

    @Test
    void fullSessionLifecycle_importDefineCreateQuery() {
        session.submit("import java.util.ArrayList;");

        session.submit("class Employee { String name; int salary; }");

        var result = session.submit("var emp = new Employee()");
        assertThat(result.snippet().value()).isNotNull();

        session.submit("emp.name = \"Alice\"");
        session.submit("emp.salary = 75000");

        var nameResult = session.submit("emp.name");
        assertThat(nameResult.snippet().value()).isEqualTo("Alice");

        var salaryResult = session.submit("emp.salary");
        assertThat(salaryResult.snippet().value()).isEqualTo(75000);
    }

    @Test
    void crossSnippetVariableVisibility() {
        session.submit("var base = 50000;");
        session.submit("var bonus = 10000;");
        var result = session.submit("base + bonus");
        assertThat(result.snippet().value()).isEqualTo(60000);
    }

    @Test
    void arithmeticAcrossSnippets() {
        session.submit("var hours = 2080;");
        session.submit("var rate = 50;");
        var result = session.submit("hours * rate");
        assertThat(result.snippet().value()).isEqualTo(104000);
    }

    @Test
    void stringOperationsAcrossSnippets() {
        session.submit("var firstName = \"Alice\";");
        session.submit("var lastName = \"Smith\";");
        var result = session.submit("firstName + \" \" + lastName");
        assertThat(result.snippet().value()).isEqualTo("Alice Smith");
    }

    @Test
    void listOperationsWithImport() {
        session.submit("import java.util.ArrayList;");
        session.submit("var names = new ArrayList(java.util.List.of(\"Alice\", \"Bob\", \"Carol\"));");
        var result = session.submit("names.size()");
        assertThat(result.snippet().value()).isEqualTo(3);
    }

    @Test
    void classWithMethodsUsedAcrossSnippets() {
        session.submit("class PayCalculator { int annual(int monthly) { return monthly * 12; } }");
        session.submit("var calc = new PayCalculator();");
        var result = session.submit("calc.annual(5000)");
        assertThat(result.snippet().value()).isEqualTo(60000);
    }

    @Test
    void multipleClassesInteract() {
        session.submit("class Department { String name; }");
        session.submit("class Employee { String name; Department dept; }");
        session.submit("var eng = new Department()");
        session.submit("eng.name = \"Engineering\"");
        session.submit("var emp = new Employee()");
        session.submit("emp.name = \"Alice\"");
        session.submit("emp.dept = eng");
        var result = session.submit("emp.dept.name");
        assertThat(result.snippet().value()).isEqualTo("Engineering");
    }

    @Test
    void resetThenContinue() {
        session.submit("var x = 42;");
        session.reset();
        assertThat(session.variables()).isEmpty();
        session.submit("var y = 99;");
        var result = session.submit("y");
        assertThat(result.snippet().value()).isEqualTo(99);
    }

    @Test
    void errorDoesNotCorruptSession() {
        session.submit("var good = 100;");
        try { session.submit("1 / 0"); } catch (ReplException ignored) {}
        try { session.submit("undefinedVar"); } catch (ReplException ignored) {}
        try { session.submit("class {"); } catch (ReplException ignored) {}
        var result = session.submit("good + 1");
        assertThat(result.snippet().value()).isEqualTo(101);
    }

    @Test
    void snippetKindsTrackedCorrectly() {
        session.submit("import java.util.HashMap;");
        session.submit("var x = 1;");
        session.submit("class Foo { }");
        session.submit("1 + 2");

        var snippets = session.snippets();
        assertThat(snippets).extracting(Snippet::kind)
            .containsExactly(
                SnippetKind.IMPORT,
                SnippetKind.VARIABLE,
                SnippetKind.TYPE,
                SnippetKind.EXPRESSION);
    }

    @Test
    void heavySession_manySnippetsNoPerformanceDegradation() {
        long start = System.currentTimeMillis();
        for (int i = 0; i < 100; i++) {
            session.submit("var v" + i + " = " + i + ";");
        }
        var result = session.submit("v0 + v99");
        assertThat(result.snippet().value()).isEqualTo(99);
        long elapsed = System.currentTimeMillis() - start;
        assertThat(elapsed).isLessThan(10_000);
    }
}
