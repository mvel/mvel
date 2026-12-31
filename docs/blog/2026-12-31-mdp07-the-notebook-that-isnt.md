---
layout: post
title: "The Notebook That Isn't"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, shell, notebook, tamboui, vscode, architecture, vision]
series: issue-500-mvel-repl
---

# The Notebook That Isn't

Yesterday I had a REPL and was thinking about a category. Today the category found its shape.

It started with Phase 2 — adding Tamboui panels to the REPL. Split the terminal into an input pane and a state pane, show variables updating live, add syntax highlighting. Standard TUI upgrade. But then each design question pulled at the same thread until the whole spool unravelled.

![Four-layer architecture — MvelShell to Frontend](images/mvel-shell-layers.svg)

## The merge

The first question was about the state panel. I'd been thinking in categories — tabs for variables, tabs for methods, tabs for types. Separate views of separate things. But everything in a REPL session is chronological. You define a variable, then a method, then run an expression. It's a timeline. Show it as one list. Use toggle pills to filter by kind — not exclusive tabs, pills you turn on and off. See variables and methods together, or just variables, or everything.

That was the moment the REPL and the notebook became the same thing. A notebook cell is a snippet. A notebook file is a serialized sequence of snippets. The REPL creates snippets interactively; a notebook loads them from a file. Same backend, different input surface.

`ReplSession` became `MvelShell`. Not a rename — a restructuring. The shell manages named contexts. Each context is an isolated evaluation environment with its own variables, imports, snippets, and dependency graph. Load customer data into one context, product data into another. Cross-reference with qualified syntax: `customers::topSpenders`. Or keep them isolated. The choice is explicit.

## The layers

What emerged is a four-layer architecture where each layer is a reuse boundary:

**Layer 1 — MvelShell.** Evaluation, contexts, file loading, listeners. Every frontend shares this.

**Layer 2 — ShellPresenter.** Presentation logic — filtering, selection state, formatted entries, dependency highlighting, graph data. Written once. Tamboui reads it. VS Code reads it. Any future frontend reads it.

**Layer 3 — Page model.** A declarative component tree describing what to render. Based on CaseHub's Pages — tables, charts, text, dashboards. Each frontend interprets at its capability level. Tamboui renders a sparkline. VS Code renders an interactive chart. A linked web page renders the full dashboard. Same definition, graceful degradation.

**Layer 4 — Frontend renderer.** The actual pixels (or characters). JLine prints text. Tamboui draws widgets. VS Code renders webviews. A browser renders HTML. Each renderer declares a capability profile — the subset of Page components it can handle. A linter validates definitions against target profiles at authoring time.

## Three frontends, one cadence

The original plan was: build Tamboui, then maybe VS Code later. The design conversation went differently. If you're building a reuse layer, validate it under real pressure. Build all three frontends in parallel. Not sequentially — not "finish Tamboui then start VS Code." Horizontally. Each feature level across all three frontends before going deeper.

Level 1: basic eval works in JLine, Tamboui, and VS Code notebook cells. Level 2: state display works in all three. Level 3: named contexts. Level 4: syntax highlighting. Level 5: dependency visualization. No frontend gets ahead. ShellPresenter is validated at every step.

VS Code connects to MvelShell via a kernel protocol — JSON-RPC over stdio, the same pattern Jupyter uses. Notebook cells are snippets. The variable inspector reads ShellPresenter state. The dependency panel is a webview. Same backend, richer rendering.

![Horizontal increments across frontends](images/horizontal-increments.svg)

## What it becomes

The vision that emerged through the session isn't a REPL with panels. It's a multi-viewed notebook architecture where the application IS the shell:

- **Scripting** — ad-hoc MVEL expressions over data
- **Notebooks** — reproducible analysis, shareable as files
- **Live dashboards** — Page definitions over live data feeds, rendered on any frontend
- **Tutorials** — MVEL scripts that drive the shell and narrate themselves, with chapters and steps borrowed from CaseHub's playbook structure
- **Agent management** — LLM agents as first-class MVEL objects, spawned and monitored interactively
- **CaseHub integration** — NLP for voice/text interaction, connectors for TTS/STT, peered Tambouis for multi-surface coordination

A dashboard isn't a screen someone coded. It's a Page assembled from MVEL expressions, catalogued for reuse, rendered wherever the user is. `dashboard("sales-overview")` — one call, any frontend.

The plan is 15 tasks across 8 batches. The foundation is Batch 1: rename the backend, add contexts, wire the listener, retrofit JLine. Everything else stacks on that.

I started the day thinking about panels. I ended it thinking about what happens when the expression layer, the visualization layer, and the interaction layer are all the same thing.
