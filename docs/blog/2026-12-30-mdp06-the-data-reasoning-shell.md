---
layout: post
title: "The Data Reasoning Shell"
date: 2026-12-30
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, repl, jshell, design, vision]
series: issue-500-mvel-repl
---

# The Data Reasoning Shell

I started today thinking about a REPL. I ended it thinking about a category.

The REPL itself is built. `ReplSession` holds a persistent `EvalContext` across inputs, a `SnippetStore` that tracks everything submitted, and a `DependencyGraph` that knows what depends on what. A `replSnippet` grammar rule in the ANTLR4 parser accepts imports, top-level methods, class declarations, variable declarations, statements, and expressions — the full set of snippet types JShell handles, without contaminating the existing `mvelStart` rule that file-mode compilation uses.

![REPL session architecture — session engine with pluggable views](images/repl-session-architecture.svg)

The first design decision was the one that mattered most: `.mvel` files are compilation units, like `.java`. The REPL is a separate mode with its own rules. I'd been carrying a quote from #804 — "a `.mvel` file is a sequence of snippets, interactive mode is one snippet at a time" — and when I stress-tested it from first principles, it fell apart. A file that contains both class declarations and top-level statements is ambiguous. A heuristic that decides mode from content is fragile. A parser that accepts both is a parser that accepts neither cleanly. The fix is separation: file mode and REPL mode are different contexts with deliberately different grammars, not a heuristic switching between two interpretations of the same input.

The second decision was dependency tracking with impact preview. JShell silently cascades invalidation when you drop a snippet — dependents just stop working. The MVEL REPL shows you what will break before it happens. Redefining a class triggers the same preview: "2 variables hold old-Point instances, `distanceTo` references Point. Proceed?" This turns out to matter more than I expected. A REPL without dependency visibility is a REPL where you're afraid to change things.

But the design conversation that followed is what changed my view of the project.

It started with datasources. What if the REPL could `:connect db jdbc:postgresql://warehouse/inventory` and then navigate the database with OOPath? `db./orders[total > 1000].customer.name` — no JDBC boilerplate, no ResultSet iteration, just typed navigation. MVEL already has the infrastructure: trait proxying gives typed views over untyped data, schema types give structure from JSON/YAML/OpenAPI specs, OOPath gives deep traversal, shadow architecture gives change observation.

Then currency. MVEL already has currency types with exchange rates (#608). Wire a live forex provider into the REPL session and `100#USD + 50#EUR` resolves with real-time rates. No other REPL has language-level currency arithmetic.

Then IoT. MVEL has unit-aware quantities. Connect an MQTT broker and `sensors./line-1/temperature#hot` evaluates fuzzy membership over live sensor data. No other REPL has fuzzy evaluation as a language primitive, let alone over streaming data.

Then Drools. MVEL is already a Drools dependency. Define rules interactively in the REPL. Wire them to live datasources. Watch inference fire in real-time. See the truth maintenance chain — why does this fact exist? The REPL's dependency graph extends naturally to rule dependencies.

Each of these is a feature. Together they're a category.

Wolfram Mathematica is the gold standard for a "thinking REPL" — expressions with physical units, uncertainty propagation, statistical inference, all built into the language. But Wolfram can't connect to your production database, subscribe to your Kafka stream, or run inference rules over your enterprise data. It's a closed computational environment over curated mathematical knowledge.

MVEL3 already has the mathematical type system: unit-aware quantities, dimensional algebra, temperature conversions, currency exchange, uncertainty propagation, Bayesian inference, fuzzy reasoning, ranges, intervals, percentages. What it didn't have was data connectivity. The datasource provider SPI (#807) adds that. The notebook surface (#808) makes it shareable and reproducible. VS Code's Notebook API — which is not Jupyter-specific — gives it a browser deployment story with zero install via code-server.

The positioning writes itself: Wolfram is a knowledge engine for curated mathematical data. MVEL3 is a data reasoning shell for live enterprise data — the same mathematical expressiveness, wired to your actual systems, with an inference engine Wolfram doesn't have.

I don't know if that's where this ends up. But I know the architecture supports it. The `ReplSession` engine is view-agnostic — JLine, Tamboui, VS Code notebook, IDE panel, all just skins over the same `submit()`/`remove()`/`variables()` API. The datasource provider SPI is `ServiceLoader`-based — add a JAR, get a new data source type. The dependency graph tracks snippets, variables, classes, and methods uniformly — extending it to Drools rules is a data model question, not an architecture change.

The REPL itself — the thing I actually built today — is 12 source files. The vision it opened up is what I'll be thinking about for a while.
