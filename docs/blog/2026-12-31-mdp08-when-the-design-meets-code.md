---
layout: post
title: "When the Design Meets Code"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, shell, tamboui, architecture, implementation, contexts]
series: issue-500-mvel-repl
---

# When the Design Meets Code

*Continues from [The Notebook That Isn't](2026-12-31-mdp07-the-notebook-that-isnt.md).*

Yesterday I designed a four-layer architecture for the MVEL Shell. Today I built the first three layers. The design held — but code has opinions that specs don't.

## The extraction

ReplSession was 416 lines doing everything: parsing, evaluation, variable management, imports, file loading, statement splitting, context rebuilding. The plan said to extract it into MvelContext and wrap that in MvelShell. Mechanically straightforward. What made it interesting was deciding where the listeners fire.

![Before and after the extraction](images/mvel-shell-extraction.svg)

ShellListener has eight event callbacks. The obvious ones — `onSnippetAdded`, `onReset` — just fire after the mutation. The interesting one was `onVariableChanged`. The design review (R1-09) flagged that STATEMENT reassignments need to fire this event. If you type `x = 42;` and x already exists, that's not a new snippet — it's a statement that modifies a variable. The only way to catch it: snapshot the variables before evaluation, compare after. Any diff fires `onVariableChanged`.

![Event flow from MvelContext through ShellListener to consumers](images/mvel-shell-event-flow.svg)

The other non-obvious decision was R1-16: reset fires once. When you type `:reset`, the intuitive implementation would fire `onSnippetRemoved` for every snippet, then clear. That's wrong — it generates a storm of events that every listener has to process individually, and the semantics are misleading. A reset isn't a sequence of removals. It's a state wipe. One `onReset` event. The listener rebuilds from empty.

ReplSession survives as a thin delegate. Five lines per method, all forwarding to MvelContext. Every existing test passes without changes. That's the extraction working as designed — the API didn't change, only the internals.

## The Tamboui surprise

The plan said Tamboui 0.8.0-SNAPSHOT. The local Maven repo had 0.4.0. I sent Claude to research the actual API from the jar sources while I continued with the backend work.

What came back changed the implementation approach. Tamboui uses immediate-mode rendering — `render()` returns a fresh element tree every frame, state lives in instance fields. The plan had a PanelManager class with `addPanel`/`removePanel`/`focusPanel` for managing the layout dynamically. In an immediate-mode framework, that abstraction doesn't exist. The layout is just a function of state. No registration, no lifecycle, no panel bookkeeping. You compose elements in `render()` and the framework diffs them.

```java
return dock()
    .top(text(" MVEL3 Shell").bold().cyan())
    .bottom(row(text(prompt).bold(), textInput(inputState).onSubmit(this::handleSubmit)))
    .center(dock()
        .left(panel("Output", scrollable(column(outputElements))).rounded(),
              Constraint.percentage(60))
        .center(panel("State", renderStatePanel()).rounded()))
    .topHeight(Constraint.length(1))
    .bottomHeight(Constraint.length(3));
```

![TambouiView two-panel layout](images/mvel-shell-tamboui-layout.svg)

The other surprise: no headless test runner. Tamboui 0.4.0 has a RecordingBackend for Asciinema captures, but no Pilot API for injecting keystrokes and asserting output. The plan's integration tests that used `ToolkitTestRunner` can't be written yet. TUI rendering gets verified manually; the shell logic underneath gets tested through MvelShell and ShellPresenter directly. That's where the four-layer split pays off — the presentation layer is testable without a terminal.

## Cross-context resolution

The design said `ctx::var` syntax resolves at the semantic level (R1-01) — after parsing, check if a MethodReferenceExpr node's scope matches a known context name. That's the right approach for the core language. For the shell, I went simpler: text-level pre-processing in `MvelShell.submit()`.

Scan the input for `contextName::varName` patterns. If the context exists and has that variable, substitute the value as a literal. `default::baseSalary` where baseSalary is 50000 becomes `50000` in the expression fed to the evaluator. Unknown contexts fall through — `Integer::parseInt` stays as a Java method reference.

It's a deliberate trade-off. The text-level approach doesn't handle strings containing `::` correctly, and it can't resolve complex objects (only primitives and strings). But it works for the interactive shell where cross-context references are most useful, and it doesn't require touching the core interpreter. The semantic-level approach belongs in the transpiler, not the REPL.

## What's wired up

ShellPresenter now sits between MvelShell and both frontends. It implements ShellListener, maintains a chronological view of snippets, provides toggle filtering by kind, and pushes state changes to registered Views. TambouiView's state panel renders through the presenter — entries show with dependency highlighting (yellow for dependencies, magenta for dependents). JLineView still renders directly for now but commands go through ShellCommandHandler, which both frontends share.

The architecture from the design is real: MvelShell (eval) → ShellPresenter (presentation) → Frontend renderer. Layer 3 (Page model) doesn't exist yet. Layer 4 is JLine and Tamboui. The kernel protocol for VS Code is Batch 7.

Twelve new classes, 177 tests passing. The backend foundation is solid and the first TUI is rendering. Next session picks up syntax highlighting — progressive, lexer instant, parser async — which will be the first feature that exercises ShellPresenter's push model under real latency.
