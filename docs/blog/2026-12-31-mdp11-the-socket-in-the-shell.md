---
layout: post
title: "The Socket in the Shell"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, shell, spi, extension, plugin, architecture]
series: issue-500-mvel-repl
---

# The Socket in the Shell

*Continues from [Opening the Door](2026-12-31-mdp10-opening-the-door.md).*

The kernel protocol opened the shell to external clients. But it opened it in one direction — frontends could talk to the shell, the shell couldn't be talked to by anything else. The gap: nothing could observe what the shell was doing and push content back. No suggestions when you mistype a variable name, no explanations of what an expression does, no code generation from natural language. The shell was a closed system with windows.

This session opened a socket in the wall.

## The wrong instinct

The first instinct was to build a CaseHub-specific LLM integration — wire Langchain4j into the shell, add `:ask` and `:explain` commands, stream suggestions into a side panel. CaseHub is the intended LLM provider, it's based on Langchain4j, it's buildable locally. Straightforward.

But that instinct would have embedded LLM assumptions into the shell. An `adviseOnError()` method on a `ShellAdvisor` interface hardcodes the set of things an advisor can do. Every new capability changes the interface. And it makes the shell dependent on a specific integration point that hasn't shipped yet.

The question that unlocked the design: what if the shell doesn't know about LLM at all?

## Extension SPI

The shell gets a general-purpose extension model. Extensions observe shell events and contribute content back. The shell doesn't know what extensions do — it only knows that they exist, that they want to hear about certain events, and that they sometimes have something to say.

![Shell Extension SPI architecture showing bidirectional communication between MvelShell, ExtensionManager, extensions, and frontends](images/shell-extension-spi-architecture.svg)

Eight types in `org.mvel3.shell.spi`. The core contract is two interfaces:

```java
interface ShellExtension {
    String id();
    String displayName();
    void start(ShellExtensionHost host);
    void stop();
}

interface ShellExtensionHost {
    MvelShell shell();
    SessionSnapshot snapshot();
    void subscribe(ShellEventType type, Consumer<ShellEvent> handler);
    void publish(ExtensionEvent event);
    void registerCommand(String name, String help,
                         BiConsumer<String, ShellCommandOutput> handler);
}
```

The host is the bidirectional channel. `subscribe()` is how extensions observe — they pick the event types they care about (error occurred, expression evaluated, variable changed) and get callbacks. `publish()` is how they contribute — they push suggestions, explanations, code blocks, or notifications back through the shell to whichever frontend is active. `registerCommand()` is how they add capabilities — an extension registers `:ask` or `:explain`, and the shell's command handler dispatches to it.

The `ExtensionManager` bridges the two sides. It implements `ShellListener` (the existing observer pattern) and translates each callback into a `ShellEvent` for subscribers. When extensions publish, it routes `ExtensionEvent`s to `ExtensionListener`s — the frontends.

## The error callback

One gap in the existing architecture: `MvelShell.submit()` threw `ReplException` on errors, but no event fired. Extensions that wanted to react to errors had nothing to subscribe to. The fix was a callback on MvelShell — the `ExtensionManager` registers it, and when `submit()` catches a `ReplException`, it fires `ErrorOccurred` before re-throwing. The exception still propagates to the frontend for display; the extension event is a parallel channel.

![Sequence diagram showing error flow from user typo through shell, extension manager, advisor, and back to frontend](images/shell-extension-event-flow.svg)

## Proving it works

A `StaticAnalysisAdvisor` ships with the shell. No LLM, no external dependencies. It subscribes to `ERROR_OCCURRED` and runs Levenshtein distance against known variable, method, and type names from a `SessionSnapshot`. Type `temperture` when `temperature` is defined, and it publishes a suggestion: "Did you mean 'temperature'?"

It's simple. That's the point. It validates the full pipeline — event → subscribe → analyze → publish → frontend renders — without requiring anything outside the shell. The SPI works. CaseHub plugs in via ServiceLoader with zero changes to the shell.

## Frontends

All three frontends implement `ExtensionListener`:

- **JLine** shows suggestions inline after the error message
- **Tamboui** reads advisory events from `ShellPresenter` (which buffers streaming events by `streamId`) and can render them in a panel
- **KernelServer** serializes extension events as JSON-RPC notifications — `extensionEvent` messages that VS Code can render in a sidebar

The streaming model uses a `streamId` field on `Suggestion` and `Explanation` events. Extensions call `publish()` repeatedly with the same `streamId`; frontends append each chunk. When an LLM streams a response token-by-token, the user sees it build up in real time. `ShellPresenter` handles reassembly — partial chunks accumulate in a `StringBuilder`, and when the final chunk arrives (`complete=true`), the assembled text moves to the advisory events list.

## The plugin insight

Late in the session, we hit the question of how CaseHub actually plugs in. ServiceLoader works, but it shares the classloader — CaseHub brings Langchain4j, OkHttp, Retrofit, and a pile of transitive dependencies that could conflict with the shell's classpath.

PF4J (Plugin Framework for Java) gives each plugin its own classloader. Plugin JARs in a directory, isolated dependency trees, start/stop lifecycle. The `ShellExtension` interface maps directly to PF4J's `ExtensionPoint` pattern — same contract, different discovery.

Then the real insight: the remoting bridge is itself a PF4J plugin. The shell only ever sees PF4J plugins. One of those plugins happens to be an adapter that proxies remote extensions over JSON-RPC.

![Plugin architecture vision showing PF4J managing in-process and remote plugins through a single system](images/shell-extension-plugin-vision.svg)

One plugin system. No special cases in the shell. A Python data-analysis extension, a TypeScript NLP tool, a CaseHub instance on a different machine — all look the same to the shell. The bridge handles the wire protocol.

This is the architecture that scales. The SPI we built today is the contract. PF4J and the remoting bridge are the transport layer that makes it production-ready.

## What's next

The SPI is built. The static analysis advisor proves it works. Four issues are filed and waiting: CaseHub LLM advisor (#814), import suggestion matching fix (#815), detach notification gap (#816), and the full plugin architecture with PF4J and remoting (#817). CaseHub is buildable locally — when the current queue clears, the first real LLM-powered advisor plugs into the socket we opened today.
