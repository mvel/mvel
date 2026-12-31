package org.mvel3.repl.tamboui;

import dev.tamboui.layout.Constraint;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.app.ToolkitApp;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.event.EventResult;
import dev.tamboui.widgets.input.TextInputState;
import org.mvel3.repl.HighlightRenderer;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ReplCommand;
import org.mvel3.repl.ReplException;
import org.mvel3.repl.ShellCommandHandler;
import org.mvel3.repl.ShellCommandOutput;
import org.mvel3.repl.ShellFrontend;
import org.mvel3.repl.ShellPresenter;
import org.mvel3.repl.SnippetKind;
import org.mvel3.repl.SnippetResult;

import java.util.ArrayList;
import java.util.List;

import static dev.tamboui.toolkit.Toolkit.column;
import static dev.tamboui.toolkit.Toolkit.dock;
import static dev.tamboui.toolkit.Toolkit.panel;
import static dev.tamboui.toolkit.Toolkit.richText;
import static dev.tamboui.toolkit.Toolkit.row;
import static dev.tamboui.toolkit.Toolkit.scrollable;
import static dev.tamboui.toolkit.Toolkit.text;
import static dev.tamboui.toolkit.Toolkit.textInput;

public class TambouiView extends ToolkitApp implements ShellFrontend {

    private final MvelShell           shell;
    private final ShellCommandHandler commandHandler;
    private final ShellPresenter      presenter;
    private final HighlightRenderer   highlightRenderer = new HighlightRenderer();
    private final TextInputState      inputState   = new TextInputState();
    private final List<Element>       outputElements = new ArrayList<>();
    private final List<String>        inputHistory = new ArrayList<>();
    private       int                 historyIndex = -1;

    public TambouiView(MvelShell shell) {
        this(shell, new ShellCommandHandler(shell), new ShellPresenter(shell));
    }

    public TambouiView(MvelShell shell, ShellCommandHandler commandHandler, ShellPresenter presenter) {
        this.shell          = shell;
        this.commandHandler = commandHandler;
        this.presenter      = presenter;
        shell.addListener(presenter);
    }

    @Override
    public void run() throws Exception {
        super.run();
    }

    @Override
    protected Element render() {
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
                                                     scrollable(!outputElements.isEmpty()
                                                                ? column(outputElements.toArray(Element[]::new))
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
        var entries = presenter.entries();
        if (entries.isEmpty()) {
            return text("No snippets").dim();
        }
        var elements = new ArrayList<Element>();
        for (var entry : entries) {
            var line = new StringBuilder();
            line.append("  ").append(entry.displayName());
            if (!entry.displayType().isEmpty()) {
                line.append(": ").append(entry.displayType());
            }
            if (!entry.displayValue().isEmpty()) {
                line.append(" = ").append(entry.displayValue());
            }
            var el = text(line.toString());
            if (entry.isDependency()) {
                elements.add(el.yellow());
            } else if (entry.isDependent()) {
                elements.add(el.magenta());
            } else {
                elements.add(el);
            }
        }
        return column(elements.toArray(Element[]::new));
    }

    private void handleSubmit() {
        String input = inputState.text().trim();
        if (input.isEmpty()) {return;}

        inputHistory.add(input);
        historyIndex = inputHistory.size();
        inputState.clear();

        if (input.startsWith(":")) {
            if (input.trim().equals(":exit")) {
                quit();
                return;
            }
            addInputEcho(input);
            String cmdName = input.split("\\s+")[0].substring(1);
            String argument = ReplCommand.argumentOf(input);
            commandHandler.handle(cmdName, argument, new TambouiCommandOutput());
            return;
        }

        addInputEcho(input);
        try {
            SnippetResult result = shell.submit(input);
            displayResult(result);
        } catch (ReplException e) {
            outputElements.add(text("Error: " + (e.getMessage() != null ? e.getMessage() : e.getCause().toString())).red());
        }
    }

    private void addInputEcho(String input) {
        Line highlighted = highlightRenderer.highlightLine(input);
        Line withPrompt = Line.from(Span.raw("> ").cyan().bold()).append(highlighted);
        outputElements.add(richText(Text.from(withPrompt)));
    }

    private void displayResult(SnippetResult result) {
        var snippet = result.snippet();
        if (snippet.kind() == SnippetKind.IMPORT) {
            outputElements.add(text("Import added"));
        } else if (snippet.kind() == SnippetKind.TYPE) {
            outputElements.add(text("Defined " + snippet.id().name()));
        } else if (snippet.kind() == SnippetKind.METHOD) {
            outputElements.add(text("Defined method " + snippet.id().name()));
        } else if (snippet.value() != null) {
            String typeName = snippet.type() != null
                              ? snippet.type().getSimpleName() : "Object";
            outputElements.add(text(snippet.id().name() + ": " + typeName
                            + " = " + ShellCommandHandler.formatValue(snippet.value())));
        }
        if (!result.invalidated().isEmpty()) {
            outputElements.add(text("  Invalidated: " + result.invalidated().stream()
                                                      .map(s -> s.id().name()).toList()));
        }
    }

    private void navigateHistory(int direction) {
        if (inputHistory.isEmpty()) {return;}
        historyIndex = Math.max(0, Math.min(inputHistory.size(), historyIndex + direction));
        if (historyIndex < inputHistory.size()) {
            inputState.setText(inputHistory.get(historyIndex));
        } else {
            inputState.clear();
        }
    }

    private class TambouiCommandOutput implements ShellCommandOutput {
        @Override
        public void println(String msg)     {outputElements.add(text(msg));}

        @Override
        public void printError(String msg)  {outputElements.add(text("Error: " + msg).red());}

        @Override
        public void reset()                 {outputElements.add(text("Session reset"));}

        @Override
        public void exit()                  {quit();}
    }
}
