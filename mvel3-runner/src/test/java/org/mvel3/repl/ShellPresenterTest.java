package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ShellPresenterTest {

    private MvelShell shell;
    private ShellPresenter presenter;

    @BeforeEach
    void setUp() {
        shell = new MvelShell();
        presenter = new ShellPresenter(shell);
        shell.addListener(presenter);
    }

    @Test
    void entriesReflectSubmittedSnippetsChronologically() {
        shell.submit("var x = 1;");
        shell.submit("var y = 2;");
        var entries = presenter.entries();
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).displayName()).isEqualTo("x");
        assertThat(entries.get(1).displayName()).isEqualTo("y");
    }

    @Test
    void toggleFilterHidesKind() {
        shell.submit("var x = 1;");
        shell.submit("import java.util.List;");
        presenter.toggleFilter(SnippetKind.IMPORT);
        assertThat(presenter.entries()).hasSize(1);
        assertThat(presenter.entries().get(0).kind()).isEqualTo(SnippetKind.VARIABLE);
    }

    @Test
    void multipleFiltersCombine() {
        shell.submit("var x = 1;");
        shell.submit("import java.util.List;");
        shell.submit("2 + 3");
        presenter.toggleFilter(SnippetKind.IMPORT);
        presenter.toggleFilter(SnippetKind.EXPRESSION);
        assertThat(presenter.entries()).hasSize(1);
        assertThat(presenter.entries().get(0).kind()).isEqualTo(SnippetKind.VARIABLE);
    }

    @Test
    void allFiltersOnByDefault() {
        assertThat(presenter.filterState().isVisible(SnippetKind.VARIABLE)).isTrue();
        assertThat(presenter.filterState().isVisible(SnippetKind.IMPORT)).isTrue();
        assertThat(presenter.filterState().isVisible(SnippetKind.EXPRESSION)).isTrue();
        assertThat(presenter.filterState().isVisible(SnippetKind.METHOD)).isTrue();
        assertThat(presenter.filterState().isVisible(SnippetKind.TYPE)).isTrue();
    }

    @Test
    void viewCallbackFiresOnStateChange() {
        var updates = new AtomicInteger();
        presenter.addView(updates::incrementAndGet);
        shell.submit("var x = 1;");
        assertThat(updates.get()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void redefinedSnippetMovesToEnd() {
        shell.submit("var x = 1;");
        shell.submit("var y = 2;");
        shell.submit("var x = 3;");
        var entries = presenter.entries();
        assertThat(entries.get(0).displayName()).isEqualTo("y");
        assertThat(entries.get(1).displayName()).isEqualTo("x");
        assertThat(entries.get(1).displayValue()).isEqualTo("3");
    }

    @Test
    void resetClearsEntries() {
        shell.submit("var x = 1;");
        shell.submit("var y = 2;");
        shell.reset();
        assertThat(presenter.entries()).isEmpty();
    }

    @Test
    void formattedEntryContainsTypeAndValue() {
        shell.submit("var salary = 50000;");
        var entry = presenter.entries().get(0);
        assertThat(entry.displayName()).isEqualTo("salary");
        assertThat(entry.displayValue()).isEqualTo("50000");
        assertThat(entry.displayType()).isEqualTo("Integer");
    }

    @Test
    void formattedEntryForStringVariable() {
        shell.submit("var name = \"Alice\";");
        var entry = presenter.entries().get(0);
        assertThat(entry.displayValue()).isEqualTo("\"Alice\"");
        assertThat(entry.displayType()).isEqualTo("String");
    }
}
