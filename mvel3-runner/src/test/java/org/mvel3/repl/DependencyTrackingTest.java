package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DependencyTrackingTest {

    private MvelShell shell;
    private ShellPresenter presenter;

    @BeforeEach
    void setUp() {
        shell = new MvelShell();
        presenter = new ShellPresenter(shell);
        shell.addListener(presenter);
    }

    @Test
    void variableDependsOnAnotherVariable() {
        shell.submit("var price = 100;");
        shell.submit("var tax = price * 0.1;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("tax")))
                .containsExactly(new SnippetId("price"));
    }

    @Test
    void expressionDependsOnVariables() {
        shell.submit("var a = 10;");
        shell.submit("var b = 20;");
        shell.submit("a + b");

        var exprId = presenter.entries().stream()
                .filter(e -> e.kind() == SnippetKind.EXPRESSION)
                .findFirst().orElseThrow().id();

        assertThat(shell.activeContext().dependenciesOf(exprId))
                .containsExactlyInAnyOrder(new SnippetId("a"), new SnippetId("b"));
    }

    @Test
    void dependentsOfModifiedVariableAreTracked() {
        shell.submit("var base = 50000;");
        shell.submit("var bonus = base * 0.1;");
        shell.submit("var total = base + bonus;");

        assertThat(shell.activeContext().dependentsOf(new SnippetId("base")))
                .containsExactlyInAnyOrder(new SnippetId("bonus"), new SnippetId("total"));
    }

    @Test
    void redefinedVariableUpdatesDependencies() {
        shell.submit("var x = 1;");
        shell.submit("var y = 2;");
        shell.submit("var z = x + y;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("z")))
                .containsExactlyInAnyOrder(new SnippetId("x"), new SnippetId("y"));

        shell.submit("var z = x * 3;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("z")))
                .containsExactly(new SnippetId("x"));
        assertThat(shell.activeContext().dependenciesOf(new SnippetId("z")))
                .doesNotContain(new SnippetId("y"));
    }

    @Test
    void presenterFlagsDependenciesWhenSelected() {
        shell.submit("var salary = 50000;");
        shell.submit("var taxRate = 0.2;");
        shell.submit("var tax = salary * taxRate;");

        presenter.select(new SnippetId("tax"));
        var entries = presenter.entries();

        var salaryEntry = entries.stream()
                .filter(e -> e.displayName().equals("salary")).findFirst().orElseThrow();
        var taxRateEntry = entries.stream()
                .filter(e -> e.displayName().equals("taxRate")).findFirst().orElseThrow();
        var taxEntry = entries.stream()
                .filter(e -> e.displayName().equals("tax")).findFirst().orElseThrow();

        assertThat(salaryEntry.isDependency())
                .as("salary is a dependency of selected tax").isTrue();
        assertThat(taxRateEntry.isDependency())
                .as("taxRate is a dependency of selected tax").isTrue();
        assertThat(taxEntry.isDependency())
                .as("tax is not a dependency of itself").isFalse();
    }

    @Test
    void presenterFlagsDependentsWhenSelected() {
        shell.submit("var base = 100;");
        shell.submit("var derived = base * 2;");
        shell.submit("var unrelated = 42;");

        presenter.select(new SnippetId("base"));
        var entries = presenter.entries();

        var derivedEntry = entries.stream()
                .filter(e -> e.displayName().equals("derived")).findFirst().orElseThrow();
        var unrelatedEntry = entries.stream()
                .filter(e -> e.displayName().equals("unrelated")).findFirst().orElseThrow();

        assertThat(derivedEntry.isDependent())
                .as("derived depends on selected base").isTrue();
        assertThat(unrelatedEntry.isDependent())
                .as("unrelated does not depend on base").isFalse();
    }

    @Test
    void noDependenciesForStandaloneVariable() {
        shell.submit("var x = 42;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("x"))).isEmpty();
        assertThat(shell.activeContext().dependentsOf(new SnippetId("x"))).isEmpty();
    }

    @Test
    void resetClearsDependencies() {
        shell.submit("var a = 1;");
        shell.submit("var b = a + 1;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("b"))).isNotEmpty();

        shell.reset();

        shell.submit("var b = 99;");
        assertThat(shell.activeContext().dependenciesOf(new SnippetId("b"))).isEmpty();
    }

    @Test
    void chainedDependenciesTracked() {
        shell.submit("var a = 1;");
        shell.submit("var b = a + 1;");
        shell.submit("var c = b + 1;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("c")))
                .containsExactly(new SnippetId("b"));
        assertThat(shell.activeContext().dependentsOf(new SnippetId("a")))
                .contains(new SnippetId("b"));
    }

    @Test
    void stringLiteralsNotTrackedAsDependencies() {
        shell.submit("var name = \"hello\";");
        shell.submit("var greeting = \"Hi \" + name;");

        assertThat(shell.activeContext().dependenciesOf(new SnippetId("greeting")))
                .containsExactly(new SnippetId("name"));
    }
}
