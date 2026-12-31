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
        return activeContext().submit(input);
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
}
