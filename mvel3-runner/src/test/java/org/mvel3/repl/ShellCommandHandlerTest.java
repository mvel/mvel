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

    @Test
    void handleByStringDispatchesBuiltInCommands() {
        shell.submit("var bp = 120;");
        var h   = new ShellCommandHandler(shell, null);
        var out = new TestOutput();
        h.handle("vars", null, out);
        assertThat(out.lines).anyMatch(line -> line.contains("bp"));
    }

    @Test
    void handleByStringDispatchesExtensionCommands() {
        var mgr = new org.mvel3.shell.spi.ExtensionManager(shell);
        var ext = new org.mvel3.shell.spi.ExtensionManagerTest.RecordingExtension("cmd-test");
        mgr.registerAndStart(ext);
        ext.host.registerCommand("triage", "Triage patient",
                                 (arg, out) -> out.println("Triaging: " + arg));

        var h   = new ShellCommandHandler(shell, mgr);
        var out = new TestOutput();
        h.handle("triage", "patient-7", out);

        assertThat(out.lines).containsExactly("Triaging: patient-7");
    }

    @Test
    void handleByStringReportsUnknownCommand() {
        var h   = new ShellCommandHandler(shell, null);
        var out = new TestOutput();
        h.handle("nonexistent", null, out);
        assertThat(out.errors).anyMatch(l -> l.contains("Unknown command"));
    }

    @Test
    void builtInCommandTakesPriorityOverExtension() {
        var mgr = new org.mvel3.shell.spi.ExtensionManager(shell);
        var ext = new org.mvel3.shell.spi.ExtensionManagerTest.RecordingExtension("override-test");
        mgr.registerAndStart(ext);
        ext.host.registerCommand("vars", "Override vars",
                                 (arg, out) -> out.println("EXTENSION VARS"));

        var h = new ShellCommandHandler(shell, mgr);
        shell.submit("var pulse = 72;");
        var out = new TestOutput();
        h.handle("vars", null, out);

        assertThat(out.lines).noneMatch(line -> line.contains("EXTENSION VARS"));
        assertThat(out.lines).anyMatch(line -> line.contains("pulse"));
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
