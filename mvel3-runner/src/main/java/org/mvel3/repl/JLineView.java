package org.mvel3.repl;

import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.DefaultParser;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;

public class JLineView implements ShellFrontend, org.mvel3.shell.spi.ExtensionListener {

    private final    MvelShell           shell;
    private final    ShellCommandHandler commandHandler;
    private          Terminal            terminal;
    private          LineReader          reader;
    private          PrintWriter         out;
    private volatile boolean             running = true;

    public JLineView(MvelShell shell) {
        this(shell, new ShellCommandHandler(shell));
    }

    public JLineView(MvelShell shell, ShellCommandHandler commandHandler) {
        this.shell          = shell;
        this.commandHandler = commandHandler;
    }

    @Override
    public void run() throws IOException {
        terminal = TerminalBuilder.builder().system(true).build();
        out      = terminal.writer();

        Path historyDir = Path.of(System.getProperty("user.home"), ".mvel3");
        Files.createDirectories(historyDir);

        DefaultParser parser = new DefaultParser();
        parser.setEofOnUnclosedBracket(
                DefaultParser.Bracket.CURLY,
                DefaultParser.Bracket.ROUND,
                DefaultParser.Bracket.SQUARE);

        reader = LineReaderBuilder.builder()
                                  .terminal(terminal)
                                  .parser(parser)
                                  .highlighter(new JLineMvelHighlighter())
                                  .variable(LineReader.HISTORY_FILE, historyDir.resolve("history"))
                                  .build();

        out.println("MVEL3 REPL (type :help for commands, :exit to quit)");

        ShellCommandOutput cmdOutput = new ShellCommandOutput() {
            @Override
            public void println(String text)    {out.println(text);}

            @Override
            public void printError(String text) {out.println("Error: " + text);}

            @Override
            public void reset()                 {out.println("Session reset");}

            @Override
            public void exit()                  {running = false;}
        };

        try {
            while (running) {
                String prompt = shell.contextNames().size() > 1
                                ? shell.activeContext().name() + "> " : "> ";
                String input;
                try {
                    input = reader.readLine(prompt);
                } catch (UserInterruptException e) {
                    continue;
                } catch (EndOfFileException e) {
                    break;
                }

                if (input == null || input.isBlank()) {continue;}

                if (input.startsWith(":")) {
                    String cmdName = input.split("\\s+")[0].substring(1);
                    String argument = ReplCommand.argumentOf(input);
                    commandHandler.handle(cmdName, argument, cmdOutput);
                    continue;
                }

                try {
                    SnippetResult result = shell.submit(input);
                    displayResult(result);
                } catch (ReplException e) {
                    displayError(e);
                }
            }
        } finally {
            terminal.close();
        }
    }

    private void displayResult(SnippetResult result) {
        var snippet = result.snippet();
        if (snippet.kind() == SnippetKind.IMPORT) {
            out.println("Import added");
            return;
        }
        if (snippet.kind() == SnippetKind.TYPE) {
            out.println("Defined " + snippet.id().name());
            return;
        }
        if (snippet.kind() == SnippetKind.METHOD) {
            out.println("Defined method " + snippet.id().name());
            return;
        }
        if (snippet.kind() == SnippetKind.VARIABLE) {
            String typeName = snippet.value() != null
                              ? snippet.value().getClass().getSimpleName() : "null";
            out.println(snippet.id().name() + ": " + typeName
                        + " = " + ShellCommandHandler.formatValue(snippet.value()));
            return;
        }
        if (snippet.value() != null) {
            String typeName = snippet.type() != null
                              ? snippet.type().getSimpleName() : "Object";
            out.println(snippet.id().name() + ": " + typeName
                        + " = " + ShellCommandHandler.formatValue(snippet.value()));
        }
        if (!result.invalidated().isEmpty()) {
            out.println("  Invalidated: " + result.invalidated().stream()
                                                  .map(s -> s.id().name())
                                                  .toList());
        }
    }

    private void displayError(ReplException e) {
        String msg = e.getMessage();
        if (msg != null) {
            out.println("Error: " + msg);
        } else {
            out.println("Error: " + e.getCause());
        }
    }

    @Override
    public void onExtensionEvent(org.mvel3.shell.spi.ExtensionEvent event) {
        if (out == null) {return;}
        if (event instanceof org.mvel3.shell.spi.ExtensionEvent.Suggestion s) {
            if (!s.streaming() || s.complete()) {
                out.println("  > " + s.content());
                if (s.codeSnippet() != null) {
                    out.println("    Try: " + s.codeSnippet());
                }
            }
        } else if (event instanceof org.mvel3.shell.spi.ExtensionEvent.Notification n) {
            String prefix;
            if (n.severity() == org.mvel3.shell.spi.ExtensionEvent.Severity.WARNING) {
                prefix = "  [warn] ";
            } else if (n.severity() == org.mvel3.shell.spi.ExtensionEvent.Severity.ERROR) {
                prefix = "  [error] ";
            } else {
                prefix = "  [info] ";
            }
            out.println(prefix + n.message());
        }
    }

}
