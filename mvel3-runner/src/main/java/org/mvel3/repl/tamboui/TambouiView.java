package org.mvel3.repl.tamboui;

import dev.tamboui.layout.Constraint;
import dev.tamboui.toolkit.app.ToolkitApp;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.event.EventResult;
import dev.tamboui.widgets.input.TextInputState;
import dev.tamboui.widgets.list.ListState;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ReplCommand;
import org.mvel3.repl.ReplException;
import org.mvel3.repl.ShellCommandHandler;
import org.mvel3.repl.ShellCommandOutput;
import org.mvel3.repl.ShellFrontend;
import org.mvel3.repl.SnippetKind;
import org.mvel3.repl.SnippetResult;

import java.util.ArrayList;
import java.util.List;

import static dev.tamboui.toolkit.Toolkit.column;
import static dev.tamboui.toolkit.Toolkit.dock;
import static dev.tamboui.toolkit.Toolkit.panel;
import static dev.tamboui.toolkit.Toolkit.row;
import static dev.tamboui.toolkit.Toolkit.scrollable;
import static dev.tamboui.toolkit.Toolkit.text;
import static dev.tamboui.toolkit.Toolkit.textInput;

public class TambouiView extends ToolkitApp implements ShellFrontend {

    private final MvelShell shell;
    private final ShellCommandHandler commandHandler;
    private final TextInputState inputState = new TextInputState();
    private final ListState outputListState = new ListState();
    private final List<String> outputLines = new ArrayList<>();
    private final List<String> inputHistory = new ArrayList<>();
    private int historyIndex = -1;

    public TambouiView(MvelShell shell) {
        this.shell = shell;
        this.commandHandler = new ShellCommandHandler(shell);
    }

    @Override
    public void run() throws Exception {
        super.run();
    }

    @Override
    protected Element render() {
        var outputElements = outputLines.stream()
                                        .map(line -> {
                                            if (line.startsWith("Error: ")) {
                                                return (Element) text(line).red();
                                            }
                                            if (line.startsWith("> ")) {
                                                return (Element) text(line).cyan().bold();
                                            }
                                            return (Element) text(line);
                                        })
                                        .toArray(Element[]::new);

        String prompt = shell.contextNames().size() > 1
                        ? shell.activeContext().name() + "> " : "> ";

        return dock()
                       .top(text(" MVEL3 Shell").bold().cyan())
                       .bottom(
                               row(
                                       text(prompt).bold(),
                                       textInput(inputState)
                                               .id("input")
                                               .onSubmit(this::handleSubmit)
                                  )
                              )
                       .center(
                               dock()
                                       .left(
                                               panel("Output",
                                                     scrollable(outputElements.length > 0
                                                                ? column(outputElements)
                                                                : text("Type an expression to begin").dim())
                                                    ).rounded(),
                                               Constraint.percentage(60)
                                            )
                                       .center(
                                               panel("State",
                                                     renderStatePanel()
                                                    ).rounded()
                                              )
                              )
                       .topHeight(Constraint.length(1))
                       .bottomHeight(Constraint.length(3))
                       .id("main")
                       .focusable()
                       .onKeyEvent(event -> {
                           if (event.isUp()) {
                               navigateHistory(-1);
                               return EventResult.HANDLED;
                           }
                           if (event.isDown()) {
                               navigateHistory(1);
                               return EventResult.HANDLED;
                           }
                           if (event.isQuit()) {
                               quit();
                               return EventResult.HANDLED;
                           }
                           return EventResult.UNHANDLED;
                       });
    }

    private Element renderStatePanel() {
        var ctx = shell.activeContext();
        var vars = ctx.variables();
        if (vars.isEmpty()) {
            return text("No variables").dim();
        }
        var entries = new ArrayList<Element>();
        for (var entry : vars.entrySet()) {
            String type = entry.getValue() != null
                    ? entry.getValue().getClass().getSimpleName() : "null";
            entries.add(text("  " + entry.getKey() + ": " + type
                    + " = " + ShellCommandHandler.formatValue(entry.getValue())));
        }
        return column(entries.toArray(Element[]::new));
    }

    private void handleSubmit() {
        String input = inputState.text().trim();
        if (input.isEmpty()) return;

        inputHistory.add(input);
        historyIndex = inputHistory.size();
        inputState.clear();

        ReplCommand cmd = ReplCommand.parse(input);
        if (cmd != null) {
            if (cmd == ReplCommand.EXIT) {
                quit();
                return;
            }
            outputLines.add("> " + input);
            commandHandler.handle(cmd, ReplCommand.argumentOf(input), new TambouiCommandOutput());
            return;
        }

        outputLines.add("> " + input);
        try {
            SnippetResult result = shell.submit(input);
            displayResult(result);
        } catch (ReplException e) {
            outputLines.add("Error: " + (e.getMessage() != null ? e.getMessage() : e.getCause().toString()));
        }
    }

    private void displayResult(SnippetResult result) {
        var snippet = result.snippet();
        if (snippet.kind() == SnippetKind.IMPORT) {
            outputLines.add("Import added");
        } else if (snippet.kind() == SnippetKind.TYPE) {
            outputLines.add("Defined " + snippet.id().name());
        } else if (snippet.kind() == SnippetKind.METHOD) {
            outputLines.add("Defined method " + snippet.id().name());
        } else if (snippet.value() != null) {
            String typeName = snippet.type() != null
                    ? snippet.type().getSimpleName() : "Object";
            outputLines.add(snippet.id().name() + ": " + typeName
                    + " = " + ShellCommandHandler.formatValue(snippet.value()));
        }
        if (!result.invalidated().isEmpty()) {
            outputLines.add("  Invalidated: " + result.invalidated().stream()
                    .map(s -> s.id().name()).toList());
        }
    }

    private void navigateHistory(int direction) {
        if (inputHistory.isEmpty()) return;
        historyIndex = Math.max(0, Math.min(inputHistory.size(), historyIndex + direction));
        if (historyIndex < inputHistory.size()) {
            inputState.setText(inputHistory.get(historyIndex));
        } else {
            inputState.clear();
        }
    }

    private class TambouiCommandOutput implements ShellCommandOutput {
        @Override public void println(String text) { outputLines.add(text); }
        @Override public void printError(String text) { outputLines.add("Error: " + text); }
        @Override public void reset() { outputLines.add("Session reset"); }
        @Override public void exit() { quit(); }
    }
}
