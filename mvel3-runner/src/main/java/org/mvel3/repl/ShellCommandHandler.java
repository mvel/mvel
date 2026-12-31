package org.mvel3.repl;

import java.nio.file.Path;
import java.util.Map;

public class ShellCommandHandler {

    private final MvelShell shell;
    private final org.mvel3.shell.spi.ExtensionManager extensionManager;

    public ShellCommandHandler(MvelShell shell) {this(shell, null);}

    public ShellCommandHandler(MvelShell shell, org.mvel3.shell.spi.ExtensionManager extensionManager) {
        this.shell            = shell;
        this.extensionManager = extensionManager;
    }

    public void handle(String commandName, String argument, ShellCommandOutput out) {
        ReplCommand builtIn = ReplCommand.parse(":" + commandName);
        if (builtIn != null) {
            handle(builtIn, argument, out);
        } else if (extensionManager != null
                   && extensionManager.handleExtensionCommand(commandName, argument, out)) {
            // Extension handled it
        } else {
            out.printError("Unknown command: :" + commandName
                           + " — type :help for available commands");
        }
    }

    public void handle(ReplCommand cmd, String argument, ShellCommandOutput out) {
        switch (cmd) {
            case VARS -> displayVars(out);
            case METHODS -> displaySnippetsOfKind(SnippetKind.METHOD, out);
            case TYPES -> displaySnippetsOfKind(SnippetKind.TYPE, out);
            case IMPORTS -> displayImports(out);
            case SNIPPETS -> displaySnippets(out);
            case REMOVE -> handleRemove(argument, out);
            case DEPS -> handleDeps(argument, out);
            case LOAD -> handleLoad(argument, out);
            case RESET -> handleReset(out);
            case REFRESH -> out.println("Not yet implemented");
            case HELP -> displayHelp(out);
            case EXIT -> out.exit();
            case CONTEXT -> handleContext(argument, out);
            case CONTEXTS -> handleContexts(out);
        }
    }

    private void displayVars(ShellCommandOutput out) {
        Map<String, Object> vars = shell.activeContext().variables();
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

    private void displaySnippetsOfKind(SnippetKind kind, ShellCommandOutput out) {
        var matching = shell.activeContext().snippets().stream()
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

    private void displayImports(ShellCommandOutput out) {
        for (String imp : shell.activeContext().imports()) {
            out.println("  import " + imp);
        }
    }

    private void displaySnippets(ShellCommandOutput out) {
        if (shell.activeContext().snippets().isEmpty()) {
            out.println("No snippets");
            return;
        }
        for (var s : shell.activeContext().snippets()) {
            String status = s.status() == SnippetStatus.INVALIDATED
                    ? " [INVALIDATED]" : "";
            out.println("  " + s.id().name() + " (" + s.kind() + ")"
                    + status + " — " + truncate(s.source(), 60));
        }
    }

    private void handleRemove(String name, ShellCommandOutput out) {
        if (name == null) {
            out.printError("Usage: :remove <name>");
            return;
        }
        var id = new SnippetId(name);
        if (shell.activeContext().snippets().stream().noneMatch(s -> s.id().equals(id))) {
            out.printError("Unknown snippet: " + name);
            return;
        }
        var impact = shell.activeContext().remove(id);
        out.println("Removed " + name);
        if (!impact.invalidated().isEmpty()) {
            out.println("  Invalidated: " + impact.invalidated().stream()
                    .map(SnippetId::name).toList());
        }
    }

    private void handleDeps(String name, ShellCommandOutput out) {
        if (name == null) {
            out.printError("Usage: :deps <name>");
            return;
        }
        var deps = shell.activeContext().dependentsOf(new SnippetId(name));
        if (deps.isEmpty()) {
            out.println("No dependents");
        } else {
            out.println("Dependents of " + name + ":");
            for (var dep : deps) {
                out.println("  " + dep.name());
            }
        }
    }

    private void handleLoad(String path, ShellCommandOutput out) {
        if (path == null) {
            out.printError("Usage: :load <file.mvel|vars.json>");
            return;
        }
        try {
            LoadResult result = shell.loadFile(Path.of(path));
            out.println("Loaded " + result.loaded() + " item(s) from " + path);
            for (String error : result.errors()) {
                out.printError("  " + error);
            }
        } catch (ReplException e) {
            out.printError(e.getMessage());
        }
    }

    private void handleReset(ShellCommandOutput out) {
        shell.reset();
        out.println("Session reset");
    }

    private void handleContext(String name, ShellCommandOutput out) {
        if (name == null) {
            out.println("Active context: " + shell.activeContext().name());
            return;
        }
        shell.switchContext(name);
        out.println("Switched to context: " + name);
    }

    private void handleContexts(ShellCommandOutput out) {
        for (String name : shell.contextNames()) {
            String marker = name.equals(shell.activeContext().name()) ? " *" : "";
            out.println("  " + name + marker);
        }
    }

    private void displayHelp(ShellCommandOutput out) {
        out.println("Commands:");
        out.println("  :vars       List variables with types and values");
        out.println("  :methods    List defined methods");
        out.println("  :types      List defined types");
        out.println("  :imports    List active imports");
        out.println("  :snippets   List all snippets with status");
        out.println("  :remove N   Remove snippet, show impact");
        out.println("  :deps N     Show dependency tree");
        out.println("  :load F     Load .mvel file or .json vars");
        out.println("  :reset      Clear all session state");
        out.println("  :context N  Create/switch context (no arg: show current)");
        out.println("  :contexts   List all contexts");
        out.println("  :help       Show this help");
        out.println("  :exit       Exit the REPL");
    }

    public static String formatValue(Object value) {
        if (value instanceof String s) return "\"" + s + "\"";
        return String.valueOf(value);
    }

    private static String truncate(String s, int max) {
        s = s.replace('\n', ' ');
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
