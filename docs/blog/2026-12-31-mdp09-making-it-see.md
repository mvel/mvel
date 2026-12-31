---
layout: post
title: "Making It See"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, shell, highlighting, dependencies, antlr4, tamboui, jline]
series: issue-500-mvel-repl
---

# Making It See

*Continues from [When the Design Meets Code](2026-12-31-mdp08-when-the-design-meets-code.md).*

Last session built the shell's backend and first TUI. This session gave it eyes — syntax highlighting and dependency tracking. Both features reuse the same ANTLR4 lexer that parses MVEL expressions, which means they evolve with the grammar for free.

## One lexer, two frontends

The highlight pipeline starts with `Mvel3Lexer`, the same generated lexer the parser uses. `MvelHighlighter` runs it on input text and maps each of the 150 token types to a category — KEYWORD, MVEL_KEYWORD, OPERATOR, STRING, NUMBER, COMMENT, LITERAL, IDENTIFIER, or DEFAULT. The output is a list of `HighlightToken(start, end, category)` records with contiguous coverage: every character in the input belongs to exactly one token.

![Highlight pipeline from lexer through adapters to both frontends](images/mvel-shell-highlight-pipeline.svg)

Two adapters consume the same token list. `JLineMvelHighlighter` implements JLine's `Highlighter` interface, converting tokens to `AttributedString` with ANSI styles — blue bold for keywords, magenta for MVEL keywords, green for strings, cyan for numbers, yellow for operators, dim white for comments. This runs on every keystroke as the user types. `HighlightRenderer` produces Tamboui `Line`/`Span` objects for the output panel, where echoed input appears with the same coloring.

The design decision that matters: the token-to-category mapping is explicit. Every token type in the grammar must appear in one of `MvelHighlighter`'s category sets. A guard test reflects over `Mvel3Lexer`'s declared constants and asserts full coverage — if someone adds `UNLESS` to the grammar, the build fails until they categorize it. The grammar is the single source of truth for what tokens exist; the highlighter is the single source of truth for how they look.

## Dependencies become visible

The `DependencyGraph` has existed since Batch 1 — the data structure was there, the edges never were. The graph was always empty because nothing told it which snippets reference which other snippets.

`IdentifierCollector` fills that gap. It runs the same `Mvel3Lexer` on snippet input, collects IDENTIFIER tokens, and matches them against known snippet names. The declared variable name is excluded — in `var tax = salary * 0.1`, "salary" is a reference but "tax" is the declaration. After the evaluator runs, `MvelContext.recordDependencies()` calls the collector and adds edges to the graph.

![Dependency tracking from submit through IdentifierCollector to the state panel](images/mvel-shell-dep-tracking.svg)

The naming inversion from the last session's review (note 4) was real: `selectedDependencies()` was calling `dependentsOf()`, and `selectedDependents()` was doing a manual reverse lookup that computed dependencies. The names said one thing, the implementations did the opposite. Fixed by swapping the implementations — `selectedDependencies()` now calls `dependenciesOf()`, `selectedDependents()` calls `dependentsOf()`.

With real data flowing, the yellow/magenta highlighting in TambouiView's state panel works. Select a snippet and its dependencies light up yellow, its dependents magenta. The visual makes the data flow through the shell session legible at a glance — which variables feed into which computations.

## The lexer does everything

Both features lean on the same insight: `Mvel3Lexer` already knows how to decompose MVEL input into meaningful tokens. Syntax highlighting uses the token types. Dependency tracking uses the IDENTIFIER tokens. Neither needs the parser — the lexer is fast enough for real-time use and correct enough for both purposes.

The limitation is that lexer-based highlighting can't do semantic coloring — it doesn't know that `Employee` is a type and `salary` is a variable. That belongs to a future async semantic pass that runs the full parser. But the lexer layer covers keywords, strings, numbers, comments, and operators, which is what users notice first.

Five new classes, two modified frontends, 58 new tests. The shell now shows its users what their expressions mean as they type them.
