package org.mvel3.repl;

import org.mvel3.shell.spi.SessionSnapshot;
import org.mvel3.shell.spi.ShellEvent;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class MvelShell {

    private final Map<String, MvelContext> contexts = new LinkedHashMap<>();
    private String activeContextName = "default";
    private final List<ShellListener> listeners = new CopyOnWriteArrayList<>();
    private Consumer<ShellEvent.ErrorOccurred> errorCallback;
    private SessionSnapshot.ErrorInfo lastError;

    public MvelShell() {
        contexts.put("default", new MvelContext("default", listeners));
    }

    public void setErrorCallback(Consumer<ShellEvent.ErrorOccurred> cb) {
        this.errorCallback = cb;
    }

    public SnippetResult submit(String input) {
        try {
            String resolved = resolveCrossContextRefs(input);
            return activeContext().submit(resolved);
        } catch (ReplException e) {
            lastError = new SessionSnapshot.ErrorInfo(input, e.getMessage());
            if (errorCallback != null) {
                errorCallback.accept(new ShellEvent.ErrorOccurred(
                        activeContext().name(), input, e.getMessage(), e));
            }
            throw e;
        }
    }

    public MvelContext activeContext() {
        return contexts.get(activeContextName);
    }

    public void addListener(ShellListener listener) {
        listeners.add(listener);
    }

    public LoadResult loadFile(Path path) {
        return activeContext().loadFile(path);
    }

    public void reset() {
        activeContext().reset();
    }

    public MvelContext createContext(String name) {
        if (contexts.containsKey(name)) {
            throw new IllegalArgumentException("Context already exists: " + name);
        }
        var ctx = new MvelContext(name, listeners);
        contexts.put(name, ctx);
        for (ShellListener l : listeners) { l.onContextCreated(name); }
        return ctx;
    }

    public void switchContext(String name) {
        if (!contexts.containsKey(name)) {
            createContext(name);
        }
        String from = activeContextName;
        activeContextName = name;
        for (ShellListener l : listeners) { l.onContextSwitched(from, name); }
    }

    public Collection<String> contextNames() {
        return Collections.unmodifiableCollection(contexts.keySet());
    }

    public MvelContext context(String name) {
        return contexts.get(name);
    }

    public SessionSnapshot snapshot() {
        MvelContext ctx = activeContext();
        Map<String, SessionSnapshot.VariableInfo> vars = new LinkedHashMap<>();
        for (var entry : ctx.variables().entrySet()) {
            vars.put(entry.getKey(), new SessionSnapshot.VariableInfo(
                    entry.getKey(), entry.getValue(),
                    entry.getValue() != null
                            ? entry.getValue().getClass().getSimpleName() : "null"));
        }
        List<Snippet> all = ctx.snippets();
        int start = Math.max(0, all.size() - 50);
        List<SessionSnapshot.HistoryEntry> history = new ArrayList<>();
        for (int i = start; i < all.size(); i++) {
            Snippet s = all.get(i);
            history.add(new SessionSnapshot.HistoryEntry(
                    s.source(),
                    s.value() != null ? String.valueOf(s.value()) : "null",
                    s.type() != null ? s.type().getSimpleName() : "void",
                    s.status() == SnippetStatus.VALID));
        }
        ContextSnapshot ctxSnap = ctx.snapshot();
        return new SessionSnapshot(
                ctx.name(), Map.copyOf(vars),
                List.copyOf(history), Set.copyOf(ctx.imports()),
                Set.copyOf(ctxSnap.methodNames()),
                Set.copyOf(ctxSnap.typeNames()),
                lastError);
    }

    private String resolveCrossContextRefs(String input) {
        StringBuilder result = new StringBuilder();
        int           i      = 0;
        while (i < input.length()) {
            int colonIdx = input.indexOf("::", i);
            if (colonIdx < 0) {
                result.append(input, i, input.length());
                break;
            }
            int ctxStart = colonIdx - 1;
            while (ctxStart >= i && isIdentChar(input.charAt(ctxStart))) {
                ctxStart--;
            }
            ctxStart++;
            String ctxName  = input.substring(ctxStart, colonIdx);
            int    varStart = colonIdx + 2;
            int    varEnd   = varStart;
            while (varEnd < input.length() && isIdentChar(input.charAt(varEnd))) {
                varEnd++;
            }
            String varName = input.substring(varStart, varEnd);

            MvelContext foreignCtx = ctxName.isEmpty() ? null : contexts.get(ctxName);
            if (foreignCtx != null && !ctxName.equals(activeContextName)
                && foreignCtx.variables().containsKey(varName)) {
                result.append(input, i, ctxStart);
                Object value = foreignCtx.variables().get(varName);
                result.append(literalFor(value));
                i = varEnd;
            } else {
                result.append(input, i, colonIdx + 2);
                i = colonIdx + 2;
            }
        }
        return result.toString();
    }

    private static boolean isIdentChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static String literalFor(Object value) {
        if (value == null) {return "null";}
        if (value instanceof String s) {return "\"" + s.replace("\"", "\\\"") + "\"";}
        if (value instanceof Character c) {return "'" + c + "'";}
        if (value instanceof Long l) {return l + "L";}
        if (value instanceof Float f) {return f + "f";}
        if (value instanceof Double d) {return String.valueOf(d);}
        return String.valueOf(value);
    }

}
