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
import java.util.Map;

public class JLineReplView {

    private final ReplSession session;
    private Terminal terminal;
    private LineReader reader;
    private PrintWriter out;

    public JLineReplView(ReplSession session) {
        this.session = session;
    }

    public void run() throws IOException {
        terminal = TerminalBuilder.builder().system(true).build();
        out = terminal.writer();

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
            .variable(LineReader.HISTORY_FILE, historyDir.resolve("history"))
            .build();

        out.println("MVEL3 REPL (type :help for commands, :exit to quit)");

        try {
            while (true) {
                String input;
                try {
                    input = reader.readLine("> ");
                } catch (UserInterruptException e) {
                    continue;
                } catch (EndOfFileException e) {
                    break;
                }

                if (input == null || input.isBlank()) continue;

                ReplCommand cmd = ReplCommand.parse(input);
                if (cmd != null) {
                    if (cmd == ReplCommand.EXIT) break;
                    handleCommand(cmd, input);
                    continue;
                }

                try {
                    SnippetResult result = session.submit(input);
                    displayResult(result);
                } catch (ReplException e) {
                    displayError(e);
                }
            }
        } finally {
            terminal.close();
        }
    }

    private void handleCommand(ReplCommand cmd, String input) {
        switch (cmd) {
            case VARS -> displayVars();
            case METHODS -> displaySnippetsOfKind(SnippetKind.METHOD);
            case TYPES -> displaySnippetsOfKind(SnippetKind.TYPE);
            case IMPORTS -> displayImports();
            case SNIPPETS -> displaySnippets();
            case REMOVE -> handleRemove(ReplCommand.argumentOf(input));
            case DEPS -> handleDeps(ReplCommand.argumentOf(input));
            case LOAD -> handleLoad(ReplCommand.argumentOf(input));
            case RESET -> handleReset();
            case REFRESH -> out.println("Not yet implemented");
            case HELP -> displayHelp();
            case EXIT -> { /* handled in loop */ }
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
                + " = " + formatValue(snippet.value()));
            return;
        }
        if (snippet.value() != null) {
            String typeName = snippet.type() != null
                ? snippet.type().getSimpleName() : "Object";
            out.println(snippet.id().name() + ": " + typeName
                + " = " + formatValue(snippet.value()));
        }
        if (!result.invalidated().isEmpty()) {
            out.println("  Invalidated: " + result.invalidated().stream()
                .map(s -> s.id().name())
                .toList());
        }
    }

    private String formatValue(Object value) {
        if (value instanceof String s) return "\"" + s + "\"";
        return String.valueOf(value);
    }

    private void displayError(ReplException e) {
        String msg = e.getMessage();
        if (msg != null) {
            out.println("Error: " + msg);
        } else {
            out.println("Error: " + e.getCause());
        }
    }

    private void displayVars() {
        Map<String, Object> vars = session.variables();
        if (vars.isEmpty()) {
            out.println("No variables defined");
            return;
        }
        for (var entry : vars.entrySet()) {
            String type = entry.getValue() != null
                ? entry.getValue().getClass().getSimpleName() : "null";
            out.println("  " + entry.getKey() + ": " + type
                + " = " + formatValue(entry.getValue()));
        }
    }

    private void displaySnippetsOfKind(SnippetKind kind) {
        var matching = session.snippets().stream()
            .filter(s -> s.kind() == kind)
            .toList();
        if (matching.isEmpty()) {
            out.println("None defined");
            return;
        }
        for (var s : matching) {
            out.println("  " + s.id().name() + " — " + truncate(s.source(), 60));
        }
    }

    private void displayImports() {
        for (String imp : session.imports()) {
            out.println("  import " + imp);
        }
    }

    private void displaySnippets() {
        if (session.snippets().isEmpty()) {
            out.println("No snippets");
            return;
        }
        for (var s : session.snippets()) {
            String status = s.status() == SnippetStatus.INVALIDATED
                ? " [INVALIDATED]" : "";
            out.println("  " + s.id().name() + " (" + s.kind() + ")"
                + status + " — " + truncate(s.source(), 60));
        }
    }

    private void handleRemove(String name) {
        if (name == null) {
            out.println("Usage: :remove <name>");
            return;
        }
        var id = new SnippetId(name);
        if (session.snippets().stream().noneMatch(s -> s.id().equals(id))) {
            out.println("Unknown snippet: " + name);
            return;
        }
        var impact = session.remove(id);
        out.println("Removed " + name);
        if (!impact.invalidated().isEmpty()) {
            out.println("  Invalidated: " + impact.invalidated().stream()
                .map(SnippetId::name).toList());
        }
    }

    private void handleDeps(String name) {
        if (name == null) {
            out.println("Usage: :deps <name>");
            return;
        }
        var deps = session.dependentsOf(new SnippetId(name));
        if (deps.isEmpty()) {
            out.println("No dependents");
        } else {
            out.println("Dependents of " + name + ":");
            for (var dep : deps) {
                out.println("  " + dep.name());
            }
        }
    }

    private void handleLoad(String path) {
        if (path == null) {
            out.println("Usage: :load <file.mvel|vars.json>");
            return;
        }
        try {
            LoadResult result = session.loadFile(Path.of(path));
            out.println("Loaded " + result.loaded() + " item(s) from " + path);
            for (String error : result.errors()) {
                out.println("  Error: " + error);
            }
        } catch (ReplException e) {
            out.println("Error: " + e.getMessage());
        }
    }

    private void handleReset() {
        session.reset();
        out.println("Session reset");
    }

    private void displayHelp() {
        out.println("Commands:");
        out.println("  :vars      List variables with types and values");
        out.println("  :methods   List defined methods");
        out.println("  :types     List defined types");
        out.println("  :imports   List active imports");
        out.println("  :snippets  List all snippets with status");
        out.println("  :remove N  Remove snippet, show impact");
        out.println("  :deps N    Show dependency tree");
        out.println("  :load F    Load .mvel file or .json vars");
        out.println("  :reset     Clear all session state");
        out.println("  :help      Show this help");
        out.println("  :exit      Exit the REPL");
    }

    private static String truncate(String s, int max) {
        s = s.replace('\n', ' ');
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
