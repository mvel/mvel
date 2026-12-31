---
layout: post
title: "Loading the REPL"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, repl, load, phase-1]
series: issue-500-mvel-repl
---

# Loading the REPL

Continued from [The Data Reasoning Shell](2026-12-30-mdp06-the-data-reasoning-shell.md).

The REPL had been missing one thing from the Phase 1 spec: `:load`. Everything else was done — snippet model, session engine, JLine3 view, dependency graph, all the commands. But `:load` was printing "not yet implemented" and that felt wrong. A REPL you can't seed from a file is a REPL that makes you retype your setup every time you launch it.

Two file types, two completely different loading strategies.

## JSON: seed the variables, skip the ceremony

`:load employees.json` reads a JSON object and injects each key-value pair directly into the session's `EvalContext`. No parsing through ANTLR, no snippet creation, no dependency tracking. The variables just appear — available immediately for expressions, invisible to `:snippets` but visible to `:vars`.

This was a deliberate choice. JSON-loaded variables are seed data — the starting context you bring into a session, not expressions you typed. Treating them as snippets would clutter the dependency graph with nodes that have no source code, no dependencies, and no invalidation semantics. They're context, not content.

Jackson does the heavy lifting. The `ObjectMapper` converts nested JSON objects into `Map<String, Object>` and arrays into `List<Object>`, which is exactly what MVEL's `MapPropertyResolver` expects. After loading `employees.json`, you can immediately write `salary * 2` and get `150000`.

## MVEL: split, submit, continue

`:load payroll.mvel` is different. The file contains actual MVEL statements — variable declarations, class definitions, expressions — and they need to run through the same `submit()` path that interactive input uses. The session needs to see the snippets, track the variables, build the dependency graph.

The interesting engineering was the statement splitter. You can't just split on newlines — a statement like `var sum = 1\n    + 2\n    + 3;` spans three lines. You can't split on semicolons blindly either — a class declaration `class Foo { int x; int y; }` has semicolons inside braces that aren't statement boundaries.

![Statement splitter state machine](images/statement-splitter-states.svg)

`splitStatements` walks the content character by character, tracking three things: brace depth, whether we're inside a string literal, and the line number where the current statement started. A semicolon at brace depth zero emits a statement. A closing brace that returns to depth zero emits a statement. Everything else accumulates. The line tracking means error messages report the right source position — "line 2: / by zero" tells you which statement in the file failed.

The key design decision for `.mvel` loading: errors don't stop execution. If line 2 throws a division by zero, lines 3 and 4 still run. The `LoadResult` reports both what succeeded and what failed, so you get a clear picture: "Loaded 2 item(s) from payroll.mvel / Error: line 2: / by zero". This matches what you'd want from a session bootstrap — load as much context as possible, report what broke, let the user fix it interactively.

![Load command file routing](images/load-command-flow.svg)

## The gap the reviewer found

The statement splitter doesn't track comments. A semicolon inside a `/* block comment */` would be treated as a statement boundary. Same for text blocks — a `"""` inside a text block would toggle the string tracker off prematurely. Both are real gaps, but the downstream ANTLR parse catches any actual syntax errors, so the worst case is a spurious error message with a slightly wrong line number. For Phase 1 — where `:load` files are short setup scripts, mostly variable assignments — this is acceptable. When the REPL becomes a general-purpose script runner, the splitter will need a proper lexer-level tokeniser.

## Phase 1 is done

With `:load` implemented, the Phase 1 spec from #500 is complete. The REPL has persistent context, snippet tracking, dependency analysis, all the inspection commands, JLine3 with history and multi-line input, and now file loading in both JSON and MVEL formats.

Phase 2 is Tamboui — the split-panel terminal UI with live variable state and syntax highlighting. That's a different kind of work: wiring a TUI framework, not extending a session engine. Fresh session territory.
