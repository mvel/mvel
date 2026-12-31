# Phase 3 — Shell Extension SPI

**Issue:** mvel/mvel#500 (Phase 3 of 5)
**Branch:** issue-500-mvel-repl
**Date:** 2026-12-31
**Depends on:** Phase 2 (complete — 271 tests, all 8 batches)

## Goal

Add a general-purpose extension model to the MVEL Shell. Extensions
observe shell events and contribute content (suggestions, explanations,
generated code) back through the shell to whichever frontend is active.
The shell knows nothing about LLM, NLP, or CaseHub — it only knows
about extensions. CaseHub implements the SPI when ready; a built-in
static analysis advisor ships as the proof-of-concept.

## Motivation

Phase 3 of issue #500 describes LLM pair mode: an LLM collaborator
that sees expression history, variable state, errors, and results —
and pushes suggestions, explanations, and generated expressions back
to the user asynchronously. Phase 4 extends this to agent mode where
the LLM drives expression execution.

CaseHub is the intended LLM integration point (D21). CaseHub's LLM
layer is based on Langchain4j. Since CaseHub is not yet released, the
integration must be optional — the shell works fully without it.

Rather than building a CaseHub-specific integration, the shell gets a
general-purpose extension SPI. CaseHub is one implementation. Other
extensions (static analysis, documentation, data profiling) plug in
via the same mechanism. The SPI serves Phases 3-5 without breaking
changes: new capabilities are new event types, not new interfaces.

## Architecture (D27)

```
MvelShell (unchanged)
  ├── MvelContext, SnippetStore, DependencyGraph, EvalContext
  ├── ShellListener (existing — shell → observer events)
  └── ExtensionManager (new — extension lifecycle + event routing)
        ├── discovers ShellExtension via ServiceLoader
        ├── provides ShellExtensionHost to each extension
        ├── routes ExtensionEvents to ExtensionListeners
        └── merges extension commands into ShellCommandHandler

ShellExtension SPI (new — org.mvel3.shell.spi)
  ├── ShellExtension — id, displayName, start(host), stop()
  ├── ShellExtensionHost — shell(), snapshot(), subscribe(), publish(),
  │                         registerCommand()
  ├── ExtensionEvent — sealed: Suggestion, Explanation, CodeBlock,
  │                    Notification
  ├── ShellEvent — sealed: ExpressionEvaluated, ErrorOccurred,
  │                VariableChanged, ContextSwitched, SnippetRemoved
  └── SessionSnapshot — immutable advisory context

Built-in Extensions
  └── StaticAnalysisAdvisor — did-you-mean, missing imports, type hints

Frontend Changes
  ├── ExtensionListener — new interface for extension event delivery
  ├── Tamboui — advisory panel via PanelManager.addPanel()
  ├── VS Code — suggestion view via kernel protocol
  └── JLine — inline suggestion display below the prompt
```

### Why not method-per-capability

An `adviseOnError()` / `explain()` / `generate()` interface hardcodes
the capability set and embeds LLM assumptions into the shell. Every new
capability changes the interface. The host model lets extensions observe
via `subscribe()`, contribute via `publish()`, and register custom
commands — without the shell knowing what extensions do.

### Why not multiple SPIs

Separate ExpressionAssistant, Explainer, Generator interfaces scatter
what is conceptually one plugin. They share state (the session context)
and in CaseHub they share the same Langchain4j backend. Multiple SPIs
means multiple ServiceLoader entries, multiple lifecycle hooks, multiple
discovery paths for one logical extension.

## SPI Interfaces (D27, D34)

All SPI types live in `mvel3-runner`, package `org.mvel3.shell.spi`.
No separate API module — CaseHub depends on `mvel3-runner` at runtime
anyway (the extension runs in the same JVM). MvelShell itself has no
JLine/Tamboui imports, so the compile-time cost is negligible.

### ShellExtension

The extension contract. Discovered via `ServiceLoader<ShellExtension>`.

```java
package org.mvel3.shell.spi;

public interface ShellExtension {
    String id();
    String displayName();
    void start(ShellExtensionHost host);
    void stop();
}
```

**Lifecycle:**
1. `ExtensionManager` discovers implementations via ServiceLoader at
   shell startup
2. For each extension: creates a `ShellExtensionHost`, calls
   `extension.start(host)`
3. Extension subscribes to events, registers commands, begins work
4. At shell shutdown: calls `extension.stop()` for each extension
5. Extensions that throw from `start()` are logged and skipped — a
   broken extension never crashes the shell

**ServiceLoader registration:**
Extensions declare themselves via
`META-INF/services/org.mvel3.shell.spi.ShellExtension`.

### ShellExtensionHost

The shell's side of the contract — provided to extensions at `start()`.

```java
package org.mvel3.shell.spi;

public interface ShellExtensionHost {
    MvelShell shell();

    SessionSnapshot snapshot();

    void subscribe(ShellEventType type, Consumer<ShellEvent> handler);

    void publish(ExtensionEvent event);

    void registerCommand(String name, String help,
                         BiConsumer<String, ShellCommandOutput> handler);
}
```

**`shell()`** — direct access to MvelShell. Extensions can query state,
and in Phase 4 (agent mode) can call `shell.submit()` to execute
expressions. The shell is not wrapped in a read-only view — extensions
are trusted code loaded via ServiceLoader, not sandboxed plugins.

**`snapshot()`** — returns an immutable `SessionSnapshot` of the active
context's current state. Thread-safe for async advisors that need to
ship context to an LLM.

**`subscribe(type, handler)`** — register for specific shell events.
Handlers are called on the shell's event thread (the thread that called
`submit()`). Handlers that need async processing (LLM calls) must
dispatch to their own thread.

**`publish(event)`** — push an `ExtensionEvent` to all registered
`ExtensionListener`s. Thread-safe — can be called from any thread
(including async LLM response threads). The `ExtensionManager` routes
to frontends, handling thread marshalling where needed (Tamboui's
`runOnRenderThread()`).

**`registerCommand(name, help, handler)`** — register a custom
colon-command. The name must not start with `:` (it's added by the
shell). If a command name conflicts with a built-in command, the
built-in wins and a warning is logged. If two extensions register the
same name, first-registered wins. Commands are unregistered
automatically when the extension stops.

## Shell Events (D28)

Events fired by the shell to extensions via `subscribe()`.

```java
package org.mvel3.shell.spi;

public enum ShellEventType {
    EXPRESSION_EVALUATED,
    ERROR_OCCURRED,
    VARIABLE_CHANGED,
    SNIPPET_REMOVED,
    SNIPPET_REDEFINED,
    CONTEXT_SWITCHED,
    CONTEXT_CREATED,
    RESET
}

public sealed interface ShellEvent {

    record ExpressionEvaluated(
        String context, String expression, Object result,
        Class<?> type, SnippetKind kind
    ) implements ShellEvent {}

    record ErrorOccurred(
        String context, String expression, String errorMessage,
        Exception cause
    ) implements ShellEvent {}

    record VariableChanged(
        String context, String name, Object value, Class<?> type
    ) implements ShellEvent {}

    record SnippetRemoved(
        String context, SnippetId id, ImpactReport impact
    ) implements ShellEvent {}

    record SnippetRedefined(
        String context, Snippet old, Snippet replacement,
        List<Snippet> invalidated
    ) implements ShellEvent {}

    record ContextSwitched(
        String from, String to
    ) implements ShellEvent {}

    record ContextCreated(
        String name
    ) implements ShellEvent {}

    record Reset(String context) implements ShellEvent {}
}
```

**Relationship to ShellListener:** `ShellEvent` mirrors the
`ShellListener` methods but as data objects rather than method calls.
The `ExtensionManager` implements `ShellListener` and translates each
callback into the corresponding `ShellEvent`, dispatching to subscribed
extensions. This decouples extensions from the listener interface and
enables selective subscription (extensions subscribe to specific event
types, not all events).

**ErrorOccurred firing:** Currently `MvelContext.submit()` throws
`ReplException` on errors. The `ExtensionManager` wraps the submit
path: when a `ReplException` is caught, it fires `ErrorOccurred`
before re-throwing. The exception still propagates to the frontend
for error display — the extension event is an additional channel.

Implementation: `ExtensionManager` registers as a `ShellListener` on
the `MvelShell`. For `ErrorOccurred`, the manager also wraps the
shell's submit path. The simplest approach: `MvelShell` gains an
`onError` callback that `ExtensionManager` registers. When `submit()`
catches a `ReplException`, it fires the callback before re-throwing.

```java
// In MvelShell
private Consumer<ShellEvent.ErrorOccurred> errorCallback;

public void setErrorCallback(Consumer<ShellEvent.ErrorOccurred> cb) {
    this.errorCallback = cb;
}

public SnippetResult submit(String input) {
    try {
        String resolved = resolveCrossContextRefs(input);
        return activeContext().submit(resolved);
    } catch (ReplException e) {
        if (errorCallback != null) {
            errorCallback.accept(new ShellEvent.ErrorOccurred(
                activeContext().name(), input, e.getMessage(), e));
        }
        throw e;
    }
}
```

## Extension Events (D28)

Events published by extensions to frontends via `publish()`.

```java
package org.mvel3.shell.spi;

public sealed interface ExtensionEvent {
    String extensionId();

    record Suggestion(
        String extensionId,
        String streamId,
        String content,
        String codeSnippet,
        boolean streaming,
        boolean complete
    ) implements ExtensionEvent {}

    record Explanation(
        String extensionId,
        String streamId,
        String content,
        boolean streaming,
        boolean complete
    ) implements ExtensionEvent {}

    record CodeBlock(
        String extensionId,
        String code,
        String description
    ) implements ExtensionEvent {}

    record Notification(
        String extensionId,
        String message,
        Severity severity
    ) implements ExtensionEvent {}

    enum Severity { INFO, WARNING, ERROR }
}
```

### Streaming model (D28)

LLM responses stream token-by-token. The SPI supports this via the
`streamId` field on `Suggestion` and `Explanation`. The protocol:

1. Extension calls `publish(Suggestion(streamId="s1", content="first chunk", streaming=true, complete=false))`
2. Extension calls `publish(Suggestion(streamId="s1", content="next chunk", streaming=true, complete=false))`
3. ...
4. Extension calls `publish(Suggestion(streamId="s1", content="final chunk", streaming=true, complete=true))`

Frontends append content from events with the same `streamId`. The
`complete` flag signals no more chunks. If a new stream starts (new
`streamId`), the previous stream is implicitly complete.

Non-streaming events use `streaming=false, complete=true` and a null
or unique `streamId`.

**Thread safety:** `publish()` is thread-safe. Extensions call it from
their own async threads (Langchain4j callback threads). The
`ExtensionManager` queues events and dispatches to `ExtensionListener`s
on the appropriate thread. For Tamboui: `runOnRenderThread()`. For
KernelServer: immediate write to stdout (already serialized by
Jackson).

## Extension Listener

New listener interface for frontends that want to display extension
content.

```java
package org.mvel3.shell.spi;

public interface ExtensionListener {
    void onExtensionEvent(ExtensionEvent event);
    void onExtensionAttached(String extensionId, String displayName);
    void onExtensionDetached(String extensionId);
}
```

**Who implements it:**
- `ShellPresenter` — adds extension events to its state model,
  notifies views
- `KernelServer` — serializes extension events as JSON-RPC
  notifications to the VS Code extension
- `JLineView` — renders suggestions inline below the prompt

`TambouiView` doesn't implement `ExtensionListener` directly — it
reads from `ShellPresenter`, which aggregates both shell and extension
state.

## SessionSnapshot (D31)

Immutable context snapshot for advisory use. Richer than
`ContextSnapshot` (which carries only names for thread-safe
highlighting).

```java
package org.mvel3.shell.spi;

public record SessionSnapshot(
    String contextName,
    Map<String, VariableInfo> variables,
    List<HistoryEntry> recentHistory,
    Set<String> imports,
    Set<String> methodNames,
    Set<String> typeNames,
    ErrorInfo lastError
) {
    public record VariableInfo(
        String name, Object value, String typeName
    ) {}

    public record HistoryEntry(
        String expression, String resultSummary,
        String resultType, boolean success
    ) {}

    public record ErrorInfo(
        String expression, String message
    ) {}
}
```

**Construction:** `MvelShell.snapshot()` (new method) builds a
`SessionSnapshot` from the active context. Variable values are
shallow-copied (the map is new, values are references — acceptable
for advisory context where the advisor reads but doesn't mutate).
`recentHistory` is populated from `SnippetStore.all()` — each snippet's
source and result become a `HistoryEntry`. Bounded to the last 50
entries to keep the snapshot compact for LLM context windows.
(`InputHistory` from the Phase 2 spec was not implemented — when it
is, `recentHistory` can include failed submissions too. For now,
`SnippetStore` captures all successful evaluations.)

**Thread safety:** The record and its nested records are immutable.
`Map` and `List` fields are unmodifiable copies. Safe to pass to
async advisor threads.

## ExtensionManager

Owns extension lifecycle and event routing. Lives in
`org.mvel3.shell.spi`.

```java
package org.mvel3.shell.spi;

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
            try {
                var host = new HostImpl(ext.id());
                ext.start(host);
                extensions.add(new LoadedExtension(ext, host));
                fireExtensionAttached(ext.id(), ext.displayName());
            } catch (Exception e) {
                // Log and skip — broken extension never crashes shell
            }
        }
    }

    public void stopAll() {
        for (var loaded : extensions) {
            try { loaded.extension().stop(); }
            catch (Exception ignored) {}
        }
        extensions.clear();
        extensionCommands.clear();
        subscriptions.clear();
    }

    public void addExtensionListener(ExtensionListener listener) {
        extensionListeners.add(listener);
    }

    // --- ShellListener implementation ---
    // Translates each callback to ShellEvent, dispatches to subscribers

    @Override
    public void onSnippetAdded(String context, Snippet snippet) {
        dispatch(ShellEventType.EXPRESSION_EVALUATED,
            new ShellEvent.ExpressionEvaluated(
                context, snippet.source(), snippet.value(),
                snippet.type(), snippet.kind()));
    }

    // ... other ShellListener methods follow the same pattern

    // --- Command integration ---

    public boolean handleExtensionCommand(String name, String argument,
                                          ShellCommandOutput out) {
        RegisteredCommand cmd = extensionCommands.get(name);
        if (cmd != null) {
            cmd.handler().accept(argument, out);
            return true;
        }
        return false;
    }

    // --- Internal ---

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

    private record LoadedExtension(
        ShellExtension extension, HostImpl host) {}

    private record RegisteredCommand(
        String extensionId, String help,
        BiConsumer<String, ShellCommandOutput> handler) {}
}
```

**Integration with ShellCommandHandler:**

`ShellCommandHandler` gains an `ExtensionManager` reference. Before
falling through to its built-in command switch, it checks
`extensionManager.handleExtensionCommand()`. Built-in commands always
take priority.

The refactor: `ShellCommandHandler` receives the raw command string
first, parses to `ReplCommand` for built-ins, then falls through to
extension commands. This keeps the enum clean (no dynamic entries)
while supporting extension commands.

```java
public void handle(String commandName, String argument, ShellCommandOutput out) {
    ReplCommand builtIn = ReplCommand.parse(commandName);
    if (builtIn != null) {
        handleBuiltIn(builtIn, argument, out);
    } else if (extensionManager != null
               && extensionManager.handleExtensionCommand(
                   commandName, argument, out)) {
        // Extension handled it
    } else {
        out.printError("Unknown command: :" + commandName
                       + " — type :help for available commands");
    }
}
```

**Namespace protection:** Two extensions registering the same command
name creates a silent conflict (first-registered wins). This is
acceptable for the REPL use case where extensions are curated, not
arbitrary. If namespace collisions become a problem, a prefix
convention can be introduced later without changing the SPI.

**Wiring:** `ShellCommandHandler` currently takes only `MvelShell` in
its constructor and is created by JLineView directly. The refactor
adds `ExtensionManager` as an optional constructor parameter.
`MvelRunner` creates the handler (with `ExtensionManager` wired) and
passes it to frontends, rather than frontends creating their own.

## Built-in StaticAnalysisAdvisor (D32)

Ships with the shell. No external dependencies. Proves the SPI works
end-to-end.

```java
package org.mvel3.shell.builtin;

public class StaticAnalysisAdvisor implements ShellExtension {

    private ShellExtensionHost host;

    @Override public String id() { return "static-analysis"; }
    @Override public String displayName() { return "Static Analysis"; }

    @Override
    public void start(ShellExtensionHost host) {
        this.host = host;
        host.subscribe(ShellEventType.ERROR_OCCURRED, this::onError);
    }

    @Override
    public void stop() { this.host = null; }

    private void onError(ShellEvent event) {
        if (event instanceof ShellEvent.ErrorOccurred err) {
            suggestFix(err);
        }
    }

    private void suggestFix(ShellEvent.ErrorOccurred err) {
        SessionSnapshot snap = host.snapshot();
        String msg = err.errorMessage();

        // Did-you-mean for undefined variables
        if (msg.contains("Cannot resolve") || msg.contains("undefined")) {
            String closest = findClosestMatch(
                extractSymbol(msg), snap.variables().keySet());
            if (closest != null) {
                host.publish(new ExtensionEvent.Suggestion(
                    id(), null,
                    "Did you mean '" + closest + "'?",
                    err.expression().replace(extractSymbol(msg), closest),
                    false, true));
            }
        }

        // Missing import hint
        if (msg.contains("Cannot resolve type")) {
            String type = extractTypeName(msg);
            String importSuggestion = suggestImport(type);
            if (importSuggestion != null) {
                host.publish(new ExtensionEvent.Suggestion(
                    id(), null,
                    "Try: import " + importSuggestion,
                    "import " + importSuggestion,
                    false, true));
            }
        }
    }
}
```

**Capabilities:**
1. **Did-you-mean** — Levenshtein distance against known variable,
   method, and type names from `SessionSnapshot`
2. **Missing import** — common JDK types mapped to their packages
   (HashMap → java.util.HashMap, Path → java.nio.file.Path, etc.)
3. **Type mismatch hint** — when assignment fails, suggest the expected
   type based on the target variable's current type
4. **Unclosed delimiter** — when a brace/paren error occurs, count
   open vs close delimiters and suggest which is missing

**ServiceLoader registration:**
`META-INF/services/org.mvel3.shell.spi.ShellExtension` in
`mvel3-runner` lists `org.mvel3.shell.builtin.StaticAnalysisAdvisor`.

## Frontend Changes

### ExtensionListener in ShellPresenter

`ShellPresenter` implements `ExtensionListener` to aggregate extension
state alongside shell state.

New state in `ShellPresenter`:
- `List<ExtensionEvent> advisoryEvents` — events from extensions,
  displayed in the advisory section
- `Map<String, StreamBuffer> activeStreams` — in-progress streaming
  events, keyed by streamId
- `Set<String> attachedExtensions` — IDs of attached extensions

New methods:
- `List<ExtensionEvent> advisoryEvents()` — filtered, ordered events
  for the advisory panel
- `String streamContent(String streamId)` — assembled content of an
  in-progress stream

When `onExtensionEvent(event)` is called:
1. If streaming: append to `StreamBuffer` for the event's `streamId`.
   When `complete`, move the assembled content to `advisoryEvents`.
2. If not streaming: add directly to `advisoryEvents`.
3. Call `notifyViews()` — Tamboui and VS Code renderers pick up the
   change.

### Tamboui Advisory Panel (D29)

When `onExtensionAttached` fires, `TambouiView` calls
`panelManager.addPanel("advisory", Position.BOTTOM, Constraint.percentage(25))`.
The panel appears below the REPL panel.

**Panel contents:**
- Extension name label
- Scrollable text area showing suggestions, explanations, notifications
- Suggestions with `codeSnippet` show the snippet in a highlighted
  code block with an "Apply" action (Enter or click) that submits
  the snippet to the shell
- Streaming content renders progressively — each chunk appends to the
  text area, cursor stays at the bottom
- Notifications use severity-based colors (INFO=blue, WARNING=yellow,
  ERROR=red)

**Panel lifecycle:**
- Created when any extension attaches
- Hidden (not removed) when all extensions detach
- Focus: Tab cycles through REPL → State → Advisory panels
- Keyboard shortcut: `Ctrl+A` toggles advisory panel visibility

### JLine Inline Display

JLine has no panels. Extension events render inline below the prompt:

```
mvel> cusotmers.size()
✗ Cannot resolve symbol: cusotmers
💡 Did you mean 'customers'? Try: customers.size()
mvel>
```

Suggestions are displayed after the error output. The user can copy-paste
or re-type. No interactive "Apply" — JLine stays simple.

### VS Code Extension Events

The kernel protocol gains new notification types:

**Kernel → Extension:**
```json
{
  "jsonrpc": "2.0",
  "method": "extensionEvent",
  "params": {
    "type": "suggestion",
    "extensionId": "static-analysis",
    "content": "Did you mean 'customers'?",
    "codeSnippet": "customers.size()",
    "streaming": false,
    "complete": true
  }
}
```

**Kernel → Extension (streaming):**
```json
{"jsonrpc":"2.0","method":"extensionEvent","params":{"type":"suggestion","extensionId":"casehub-llm","streamId":"s1","content":"customers","streaming":true,"complete":false}}
{"jsonrpc":"2.0","method":"extensionEvent","params":{"type":"suggestion","extensionId":"casehub-llm","streamId":"s1","content":".filter(c -> c.region","streaming":true,"complete":false}}
{"jsonrpc":"2.0","method":"extensionEvent","params":{"type":"suggestion","extensionId":"casehub-llm","streamId":"s1","content":" == \"EMEA\")","streaming":true,"complete":true}}
```

**Extension → Kernel (custom commands):**
```json
{"jsonrpc":"2.0","id":5,"method":"extensionCommand","params":{"command":"ask","argument":"find customers in EMEA"}}
```

The VS Code extension renders suggestions in a dedicated sidebar panel
or inline in the notebook output. Streaming content updates
progressively. Code snippets include an "Insert" action that pastes
into the active cell.

### KernelServer Changes

`KernelServer` implements `ExtensionListener`. On
`onExtensionEvent(event)`, it serializes the event as a JSON-RPC
notification and writes to stdout. On `extensionCommand` requests,
it delegates to `ExtensionManager.handleExtensionCommand()`.

New methods in `handleRequest`:
```java
case "extensionCommand" -> handleExtensionCommand(id, params);
```

## MvelShell Changes

Minimal changes to MvelShell:

1. **`setErrorCallback`** — register a callback for error events (used
   by ExtensionManager). See Shell Events section above.

2. **`snapshot()`** — build a `SessionSnapshot` from active context:
   ```java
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
   ```

3. **`extensionManager()`** — accessor for the extension manager (set
   during shell construction or initialization).

4. **Error tracking** — `MvelShell.submit()` catches `ReplException`,
   stores it as `lastError` for `SessionSnapshot`, fires error callback,
   then re-throws.

## MvelRunner Wiring

`MvelRunner` creates the `ExtensionManager` and wires it into the shell
and frontend:

```java
MvelShell shell = new MvelShell();
ExtensionManager extMgr = new ExtensionManager(shell);
extMgr.discoverAndStart();

ShellPresenter presenter = new ShellPresenter(shell);
extMgr.addExtensionListener(presenter);

ShellFrontend frontend = switch (uiMode) {
    case "jline" -> {
        var view = new JLineView(shell, presenter);
        extMgr.addExtensionListener(view);
        yield view;
    }
    case "tamboui" -> new TambouiView(shell, presenter);
    case "kernel" -> {
        var kernel = new KernelServer(shell);
        extMgr.addExtensionListener(kernel);
        yield kernel;
    }
    default -> ...
};

// On shutdown
Runtime.getRuntime().addShutdownHook(new Thread(extMgr::stopAll));
```

## Horizontal Increments (D33)

Each feature level across all three frontends before advancing:

| Level | Backend | JLine | Tamboui | VS Code |
|-------|---------|-------|---------|---------|
| 1 | ExtensionManager + ServiceLoader + StaticAnalysisAdvisor | Inline suggestions after errors | Advisory panel with suggestion display | extensionEvent notification rendering |
| 2 | Custom command registration in ShellCommandHandler | Extension commands work | Extension commands work | extensionCommand request handling |
| 3 | Streaming publish + StreamBuffer | Progressive inline display | Streaming text in advisory panel | Streaming extensionEvent concatenation |
| 4 | SessionSnapshot for advisory context | — | Context display in advisory panel | Inspector extension for snapshot data |

## Scope Boundaries

**In scope (Phase 3):**
- `ShellExtension` SPI interfaces (`ShellExtension`, `ShellExtensionHost`,
  `ExtensionEvent`, `ShellEvent`, `SessionSnapshot`)
- `ExtensionManager` (ServiceLoader discovery, lifecycle, event routing)
- `ExtensionListener` interface
- Error callback in `MvelShell` for `ErrorOccurred` events
- `MvelShell.snapshot()` for `SessionSnapshot` construction
- Custom command registration in `ShellCommandHandler` (refactor to
  support extension commands before built-in enum parsing)
- `ShellPresenter` extension event aggregation and stream buffering
- Advisory panel in Tamboui via `PanelManager.addPanel()`
- Inline suggestion display in JLine
- Extension event notifications in kernel protocol
- `extensionCommand` request handling in kernel protocol
- Built-in `StaticAnalysisAdvisor` (did-you-mean, missing import,
  type hint, unclosed delimiter)
- ServiceLoader registration for `StaticAnalysisAdvisor`

**Out of scope (tracked in #814 — CaseHub available locally, not yet on Maven Central):**
- LLM-powered CaseHub advisor (`ShellExtension` implementation) — #814
- NLP action mapping (CaseHub playbook catalogs, D23)
- Langchain4j integration (CaseHub's concern, not the shell's)
- Agent mode — Phase 4 (extensions calling `shell.submit()`)
- Peered Tamboui coordination (D22)
- CaseHub Pages rendering pipeline (D26)

**Out of scope (later phases):**
- Expression search across history (deferred from Phase 2)
- Interactive tutorial engine
- Notebook file format serialization

## Data Model Changes

### ShellCommandHandler refactor

`ShellCommandHandler.handle()` currently takes `ReplCommand` (enum).
Extension commands are not in the enum. The method signature changes:

**Before:**
```java
void handle(ReplCommand cmd, String argument, ShellCommandOutput out)
```

**After:**
```java
void handle(String commandName, String argument, ShellCommandOutput out)
```

The method resolves `commandName` to a `ReplCommand` for built-ins,
falls through to `ExtensionManager` for extension commands, and reports
unknown commands.

Callers (JLineView, TambouiView) currently parse the command string
to `ReplCommand` before calling `handle()`. That parsing moves into
`ShellCommandHandler`. Callers pass the raw command string.

### ReplCommand enum

No changes — extension commands are not added to the enum. The enum
stays as the built-in command vocabulary.

### New package

`org.mvel3.shell.spi` — all SPI interfaces and event types.
`org.mvel3.shell.builtin` — built-in extensions (StaticAnalysisAdvisor).

## Testing Strategy

### Unit tests

- **ExtensionManager:** ServiceLoader discovery with mock extensions,
  lifecycle (start/stop), event routing, error isolation (broken
  extension doesn't crash shell)
- **ShellEvent translation:** Each `ShellListener` callback produces
  the correct `ShellEvent` variant
- **ExtensionEvent routing:** `publish()` delivers to all registered
  `ExtensionListener`s
- **Stream buffering:** Multiple streaming events with same `streamId`
  are assembled correctly, `complete` flag terminates the stream
- **Command registration:** Extension commands are dispatched correctly,
  built-in commands take priority, unknown commands are reported
- **SessionSnapshot:** Snapshot is immutable, contains correct variable
  values, history is bounded, thread-safe access from multiple threads

### Integration tests

- **StaticAnalysisAdvisor end-to-end:** Submit expression with typo →
  advisor fires → suggestion event reaches listener → content matches
  expected did-you-mean
- **Custom command round-trip:** Extension registers `:test` command →
  user invokes `:test foo` → handler receives "foo" → output reaches
  `ShellCommandOutput`
- **Multi-extension isolation:** Two extensions loaded, one subscribes
  to errors, other subscribes to variables → each receives only its
  subscribed events
- **Extension crash isolation:** Extension that throws from `start()` →
  other extensions still start → shell functions normally

### Frontend tests

- **ShellPresenter:** Extension events appear in `advisoryEvents()`,
  streaming events are buffered and assembled, `onExtensionAttached`
  updates `attachedExtensions`
- **KernelServer:** Extension events are serialized as JSON-RPC
  notifications, `extensionCommand` requests are dispatched to
  `ExtensionManager`
- **JLineView:** Suggestion text appears in output after error display

### Kernel protocol tests

- **extensionEvent notification:** Verify JSON-RPC format, all event
  types serialize correctly, streaming events include streamId
- **extensionCommand request:** Verify dispatch to registered handler,
  error response for unregistered commands

## Future Direction: CaseHub Integration

When CaseHub is ready, it implements `ShellExtension`:

```java
public class CaseHubAdvisor implements ShellExtension {
    // Uses Langchain4j via CaseHub's NLP engine
    // Subscribes to ERROR_OCCURRED, EXPRESSION_EVALUATED
    // Registers :ask, :explain, :suggest commands
    // Publishes streaming Suggestion and Explanation events
}
```

CaseHub is available for local builds today (not yet on Maven Central).
The CaseHub advisor module depends on `mvel3-runner` for the SPI and
on CaseHub for LLM/NLP. It ships as an optional JAR that users add
to the classpath. ServiceLoader discovers it automatically. Tracked
as #814 — to be implemented when the current MVEL queue clears.

Phase 4 (agent mode) requires no SPI changes — the extension already
has `host.shell()` for expression execution. CaseHub's agent mode
implementation calls `shell.submit()` in a loop, observing results
and adjusting. The shell doesn't change — only the extension's behavior
becomes more autonomous.

## References

- mvel/mvel#500 — MVEL REPL issue (Phases 1-5)
- D21 — CaseHub integration direction (Phase 2 decision)
- D22 — Peered Tambouis (Phase 2 decision, future phase)
- D23 — MVEL as playbook source (Phase 2 decision, future phase)
- D26 — CaseHub Pages rendering pipeline (Phase 2 decision, future phase)
- D11 — PanelManager with dynamic add/remove (Phase 2 decision)
- D25 — Horizontal increments across frontends (Phase 2 decision)
- D27-D34 — Phase 3 decisions (this spec)
- Phase 2 spec — `2026-12-31-phase2-tamboui-console-design.md`
- MvelShell.java — shell backend (observation + contexts)
- ShellListener.java — existing observer interface
- ShellPresenter.java — presentation logic layer
- ShellCommandHandler.java — command dispatch (refactored in Phase 3)
- KernelServer.java — VS Code kernel protocol
- KernelProtocol.java — JSON-RPC constants
- ServiceLoader documentation — `java.util.ServiceLoader`
- Langchain4j StreamingChatLanguageModel — CaseHub's LLM substrate
