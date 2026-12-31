package org.mvel3.repl;

public enum ReplCommand {
    VARS, METHODS, TYPES, IMPORTS, SNIPPETS,
    REMOVE, DEPS, LOAD, RESET, REFRESH, HELP, EXIT,
    CONTEXT, CONTEXTS;

    public static ReplCommand parse(String input) {
        if (input == null || !input.startsWith(":")) return null;
        String cmd = input.split("\\s+")[0].substring(1).toLowerCase();
        try {
            return ReplCommand.valueOf(cmd.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static String argumentOf(String input) {
        String[] parts = input.split("\\s+", 2);
        return parts.length > 1 ? parts[1] : null;
    }
}
