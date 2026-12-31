---
layout: post
title: "Opening the Door"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, shell, kernel, vscode, json-rpc, integration-testing]
series: issue-500-mvel-repl
---

# Opening the Door

*Continues from [Making It See](2026-12-31-mdp09-making-it-see.md).*

Until today the MVEL Shell was a closed system. JLine and Tamboui could talk to `MvelShell`, but nothing outside the Java process could. The kernel protocol changes that — any editor, notebook surface, or language client that speaks JSON-RPC over stdio can now execute MVEL expressions, manage contexts, and receive live state updates.

## The bridge

`KernelServer` is a JSON-RPC 2.0 server that wraps `MvelShell` and exposes it over newline-delimited JSON on stdin/stdout. Seven request methods — `execute`, `variables`, `contextCreate`, `contextSwitch`, `contextList`, `loadFile`, `shutdown` — plus a `stateUpdate` notification pushed after every execution.

![Kernel protocol connecting VS Code extension to MvelShell](images/mvel-shell-kernel-protocol.svg)

The design is deliberately minimal. Each request is one line of JSON in, one line of JSON out. No Content-Length headers, no message framing beyond newline. The protocol is stateless in the HTTP sense — each request carries everything the server needs — but the underlying `MvelShell` maintains session state across requests. Variables defined in one `execute` call are available in the next.

The interesting bit is the `stateUpdate` notification. After every `execute` response, the server pushes the full variable state as a JSON-RPC notification (no `id` field — the client doesn't need to request it). This means a VS Code sidebar can show live variable state without polling. The client just listens for `stateUpdate` messages on the same stream.

## Co-location over separation

The plan originally called for a separate `mvel/mvel-vscode` repository. I changed that mid-session. The VS Code extension is tightly coupled to the kernel protocol — the TypeScript `MvelKernel` client is a mirror of `KernelServer`'s request handlers, and the `NotebookSerializer` depends on the cell execution contract the server defines. Protocol changes need to land in one commit, not be coordinated across repos.

The extension lives in `vscode-extension/` at the repo root. Maven ignores it, npm ignores the Java code, and they evolve together. The tradeoff is a mixed-language repo, but the coupling wins.

## The layer cake

With the kernel in place, the shell architecture has four distinct layers:

![Four-layer architecture from evaluation through frontends](images/mvel-shell-layer-architecture.svg)

The bottom two layers — evaluation and session — are shared by everything. The presentation layer (`ShellPresenter`, `ShellCommandHandler`, `MvelHighlighter`) transforms raw session state into something a frontend can render. The frontend layer is now four options: JLine for terminal readline, Tamboui for rich TUI, `KernelServer` for external clients, and the VS Code extension as the first such client.

Each layer talks only to the one below it. `KernelServer` talks to `MvelShell`, not to `EvalContext`. The VS Code extension talks to `KernelServer` over stdio, not to any Java class directly. This is what makes the architecture extensible without touching internals — a Jupyter kernel, an IntelliJ plugin, or an LSP-style language server would all sit at the same level as `KernelServer`.

## System verification

The integration tests exercise the full pipeline across all layers: submit through `MvelShell`, observe through `ShellPresenter`, execute over the kernel protocol, manage contexts, load files, and verify the response format. One test sends four sequential JSON-RPC requests through a `BufferedReader` — execute, execute, variables, shutdown — and asserts that the response stream contains the right interleaving of responses and notifications.

The tests also caught a real design assumption: `ShellPresenter` accumulates entries from all contexts, not just the active one. I'd written a test expecting context switching to clear the presenter's entries. It doesn't — entries from both contexts are visible. That's a known gap from an earlier review, now documented as a test rather than a comment.

## One small fix

`splitStatements` — the method that breaks `.mvel` files into individual statements for `:load` — was blind to comments. A semicolon inside `// default; may change` or `/* max; subject to review */` would split the statement. Same for braces inside block comments and quotes inside text blocks. Three new state flags (`inLineComment`, `inBlockComment`, `inTextBlock`) in the same character walker that already tracked strings and brace depth. The fix is simple; the gap was real.

Phase 2 is done. The shell has a backend, two terminal frontends, syntax highlighting, dependency tracking, a kernel protocol, and a VS Code extension scaffold. Phase 3 is the LLM integration — giving the shell a collaborator that can see the same state the user sees.
