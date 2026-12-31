package org.mvel3.repl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ShellCommandHandlerTest {

    private MvelShell shell;
    private ShellCommandHandler handler;
    private TestOutput output;

    @BeforeEach
    void setUp() {
        shell = new MvelShell();
        handler = new ShellCommandHandler(shell);
        output = new TestOutput();
    }

    @Test
    void varsCommandOutputsAllVariables() {
        shell.submit("var name = \"Alice\";");
        handler.handle(ReplCommand.VARS, null, output);
        assertThat(output.lines).anyMatch(l -> l.contains("name") && l.contains("Alice"));
    }

    @Test
    void varsCommandShowsEmptyMessage() {
        handler.handle(ReplCommand.VARS, null, output);
        assertThat(output.lines).containsExactly("No variables defined");
    }

    @Test
    void contextCommandCreatesAndSwitches() {
        handler.handle(ReplCommand.CONTEXT, "customers", output);
        assertThat(shell.contextNames()).contains("customers");
        assertThat(shell.activeContext().name()).isEqualTo("customers");
        assertThat(output.lines).anyMatch(l -> l.contains("Switched to context: customers"));
    }

    @Test
    void contextCommandWithoutArgShowsCurrent() {
        handler.handle(ReplCommand.CONTEXT, null, output);
        assertThat(output.lines).containsExactly("Active context: default");
    }

    @Test
    void contextsCommandListsAll() {
        shell.switchContext("analytics");
        shell.switchContext("reporting");
        handler.handle(ReplCommand.CONTEXTS, null, output);
        assertThat(output.lines).anyMatch(l -> l.contains("default"));
        assertThat(output.lines).anyMatch(l -> l.contains("analytics"));
        assertThat(output.lines).anyMatch(l -> l.contains("reporting") && l.contains("*"));
    }

    @Test
    void removeNonExistentSnippetUsesErrorChannel() {
        handler.handle(ReplCommand.REMOVE, "nonexistent", output);
        assertThat(output.errors).isNotEmpty();
        assertThat(output.lines).isEmpty();
    }

    @Test
    void removeWithoutArgUsesErrorChannel() {
        handler.handle(ReplCommand.REMOVE, null, output);
        assertThat(output.errors).anyMatch(l -> l.contains("Usage"));
    }

    @Test
    void loadDelegatesToShell() {
        handler.handle(ReplCommand.LOAD, "src/test/resources/repl/employees.json", output);
        assertThat(output.lines).anyMatch(l -> l.contains("Loaded"));
        assertThat(shell.activeContext().variables()).containsKey("name");
    }

    @Test
    void helpCommandOutputsAllCommands() {
        handler.handle(ReplCommand.HELP, null, output);
        assertThat(output.lines).anyMatch(l -> l.contains(":vars"));
        assertThat(output.lines).anyMatch(l -> l.contains(":context"));
        assertThat(output.lines).anyMatch(l -> l.contains(":contexts"));
        assertThat(output.lines).anyMatch(l -> l.contains(":exit"));
    }

    @Test
    void exitCommandSignalsExit() {
        handler.handle(ReplCommand.EXIT, null, output);
        assertThat(output.exited).isTrue();
    }

    @Test
    void contextVariablesAreIsolated() {
        shell.submit("var x = 1;");
        shell.switchContext("other");
        shell.submit("var y = 2;");
        handler.handle(ReplCommand.VARS, null, output);
        assertThat(output.lines).anyMatch(l -> l.contains("y"));
        assertThat(output.lines).noneMatch(l -> l.contains("x"));
    }

    static class TestOutput implements ShellCommandOutput {
        final List<String> lines = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        boolean exited = false;

        @Override public void println(String text) { lines.add(text); }
        @Override public void printError(String text) { errors.add(text); }
        @Override public void reset() { lines.add("reset"); }
        @Override public void exit() { exited = true; }
    }
}
