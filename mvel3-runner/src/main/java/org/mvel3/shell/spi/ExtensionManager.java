package org.mvel3.shell.spi;

import org.mvel3.repl.ImpactReport;
import org.mvel3.repl.MvelShell;
import org.mvel3.repl.ShellCommandOutput;
import org.mvel3.repl.ShellListener;
import org.mvel3.repl.Snippet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class ExtensionManager implements ShellListener {

    private final MvelShell shell;
    private final List<LoadedExtension> extensions = new ArrayList<>();
    private final List<ExtensionListener> extensionListeners =
            new CopyOnWriteArrayList<>();
    private final Map<ShellEventType, List<Consumer<ShellEvent>>> subscriptions =
            new ConcurrentHashMap<>();
    private final Map<String, RegisteredCommand> extensionCommands =
            new ConcurrentHashMap<>();

    public ExtensionManager(MvelShell shell) {
        this.shell = shell;
        shell.addListener(this);
        shell.setErrorCallback(this::handleError);
    }

    public void discoverAndStart() {
        ServiceLoader<ShellExtension> loader =
                ServiceLoader.load(ShellExtension.class);
        for (ShellExtension ext : loader) {
            registerAndStart(ext);
        }
    }

    public void registerAndStart(ShellExtension ext) {
        try {
            var host = new HostImpl(ext.id());
            ext.start(host);
            extensions.add(new LoadedExtension(ext, host));
            for (ExtensionListener l : extensionListeners) {
                l.onExtensionAttached(ext.id(), ext.displayName());
            }
        } catch (Exception e) {
            System.err.println("Extension '" + ext.id()
                    + "' failed to start: " + e.getMessage());
        }
    }

    public void stopAll() {
        for (var loaded : extensions) {
            try {loaded.extension().stop();} catch (Exception ignored) {}
            for (ExtensionListener l : extensionListeners) {
                l.onExtensionDetached(loaded.extension().id());
            }
        }
        extensions.clear();
        extensionCommands.clear();
        subscriptions.clear();
    }

    public void addExtensionListener(ExtensionListener listener) {
        extensionListeners.add(listener);
    }

    public boolean handleExtensionCommand(String name, String argument,
                                          ShellCommandOutput out) {
        RegisteredCommand cmd = extensionCommands.get(name);
        if (cmd != null) {
            cmd.handler().accept(argument, out);
            return true;
        }
        return false;
    }

    // --- ShellListener implementation ---

    @Override
    public void onSnippetAdded(String context, Snippet snippet) {
        dispatch(ShellEventType.EXPRESSION_EVALUATED,
                new ShellEvent.ExpressionEvaluated(
                        context, snippet.source(), snippet.value(),
                        snippet.type(), snippet.kind()));
    }

    @Override
    public void onSnippetRemoved(String context, ImpactReport impact) {
        dispatch(ShellEventType.SNIPPET_REMOVED,
                new ShellEvent.SnippetRemoved(context, impact.target(), impact));
    }

    @Override
    public void onSnippetRedefined(String context, Snippet old,
                                   Snippet replacement, List<Snippet> invalidated) {
        dispatch(ShellEventType.SNIPPET_REDEFINED,
                new ShellEvent.SnippetRedefined(context, old, replacement, invalidated));
    }

    @Override
    public void onVariableChanged(String context, String name,
                                  Object value, Class<?> type) {
        dispatch(ShellEventType.VARIABLE_CHANGED,
                new ShellEvent.VariableChanged(context, name, value, type));
    }

    @Override
    public void onContextCreated(String name) {
        dispatch(ShellEventType.CONTEXT_CREATED,
                new ShellEvent.ContextCreated(name));
    }

    @Override
    public void onContextSwitched(String from, String to) {
        dispatch(ShellEventType.CONTEXT_SWITCHED,
                new ShellEvent.ContextSwitched(from, to));
    }

    @Override
    public void onReset(String context) {
        dispatch(ShellEventType.RESET, new ShellEvent.Reset(context));
    }

    // --- Internal ---

    private void handleError(ShellEvent.ErrorOccurred error) {
        dispatch(ShellEventType.ERROR_OCCURRED, error);
    }

    private void dispatch(ShellEventType type, ShellEvent event) {
        var handlers = subscriptions.get(type);
        if (handlers != null) {
            for (var handler : handlers) {
                try { handler.accept(event); }
                catch (Exception ignored) {}
            }
        }
    }

    private void routeToFrontends(ExtensionEvent event) {
        for (ExtensionListener l : extensionListeners) {
            l.onExtensionEvent(event);
        }
    }

    private record LoadedExtension(ShellExtension extension, HostImpl host) {}

    private record RegisteredCommand(
            String extensionId, String help,
            BiConsumer<String, ShellCommandOutput> handler) {}

    private class HostImpl implements ShellExtensionHost {
        private final String extensionId;

        HostImpl(String extensionId) {
            this.extensionId = extensionId;
        }

        @Override
        public MvelShell shell() { return shell; }

        @Override
        public SessionSnapshot snapshot() {
            return shell.snapshot();
        }

        @Override
        public void subscribe(ShellEventType type, Consumer<ShellEvent> handler) {
            subscriptions.computeIfAbsent(type,
                    k -> new CopyOnWriteArrayList<>()).add(handler);
        }

        @Override
        public void publish(ExtensionEvent event) {
            routeToFrontends(event);
        }

        @Override
        public void registerCommand(String name, String help,
                                    BiConsumer<String, ShellCommandOutput> handler) {
            extensionCommands.putIfAbsent(name,
                    new RegisteredCommand(extensionId, help, handler));
        }
    }
}
