package org.mvel3.repl;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class MvelShell {

    private final Map<String, MvelContext> contexts = new LinkedHashMap<>();
    private String activeContextName = "default";
    private final List<ShellListener> listeners = new CopyOnWriteArrayList<>();

    public MvelShell() {
        contexts.put("default", new MvelContext("default", listeners));
    }

    public SnippetResult submit(String input) {
        String resolved = resolveCrossContextRefs(input);
        return activeContext().submit(resolved);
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
