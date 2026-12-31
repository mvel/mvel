---
layout: post
title: "match() Becomes a Language Construct"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matcher, grammar, antlr, transpiler, interpreter]
series: event-ruler
---

# match() Becomes a Language Construct

The event-matching engine has lived as a Java library API since it was built — `EventMatcher.create()`, `addRule()`, `match()`. The structural pattern syntax (`{ source: "aws.ec2" }`) was parsed by a hand-written `PatternParser` in mvel3-core, completely disconnected from the ANTLR grammar. You could call `EventMatcher` from Java. You could not write `match()` in an MVEL expression.

That gap closes now. `match()` is a first-class MVEL expression that returns `boolean`:

```mvel
match(event) {
  { source: "aws.ec2",
    detail: {
      state: "running" | "initializing",
      cpu: value > 90.0
    }
  } where cpu + mem > 160
}
```

![match() syntax anatomy](images/match-expression-syntax-anatomy.svg)

The pattern body mirrors document structure. Curly braces nest for hierarchy. Field predicates support exact strings, `|` alternation, `prefix()`, `matches()` for regex, and arbitrary MVEL expressions. A `where` clause adds cross-field guards evaluated after all field predicates pass.

## The Module Boundary Problem

The interesting design problem was not the grammar or the visitors — it was the dependency direction.

The grammar and both visitors (`Mvel3ToJavaParserVisitor` for the transpiler, `Mvel3InterpreterVisitor` for the interpreter) live in `mvel3-core`. The matching engine — trie, alpha network, `MatchingMachine` — lives in `mvel3-event-matcher`. The dependency arrow goes event-matcher → core. Not the other way.

For compiled mode, this resolves cleanly: the transpiler generates Java source that references `MatchExpressionSupport.matches(event, pattern)`. No compile-time dependency from core. The generated code just needs event-matcher on the classpath when it runs. `MatchExpressionSupport` caches compiled `EventMatcher` instances by pattern string in a `ConcurrentHashMap`, so the trie and alpha network are built once per unique pattern.

For interpreted mode, I wanted no dependency at all. The pattern model — `StructuralPattern`, `FieldPredicate`, `PredicateType`, `WhereGuard` — already lives in core. A new `StructuralPatternEvaluator` walks the predicates directly: string equality for exact, `startsWith` for prefix, `Pattern.matches` for regex, `InterpretedEvaluator` for expressions and where guards. No trie, no alpha network, no event-matcher import. The interpreter path trades throughput for simplicity, which is exactly the right trade for a mode that already prioritises correctness over speed.

![Dual evaluation paths](images/match-expression-dual-paths.svg)

![Module boundary](images/match-module-boundary.svg)

## The Parser Disambiguation Fight

The grammar extensions were straightforward: `MATCH_KW`, `WHERE`, `PREFIX_KW` as lexer tokens, and `matchExpression`, `structuralPattern`, `fieldPredicate`, `fieldPredicateValue` as parser rules. The parse-level tests passed on the first run.

The compiled path was another story.

MVEL's compiled path uses `Mvel3Parser::expression` as the ANTLR entry point — the `expression` rule directly, without the `mvelStart` wrapper. The expression rule is left-recursive, and ANTLR4 transforms it into a prediction table that decides which alternative to try based on the first token. When the parser saw `MATCH_KW`, it should have routed to `matchExpression`. It didn't. The prediction failed silently — the parser consumed `match(event)` via error recovery and choked on the `{`.

The root cause was that the compiled path's `parse()` method didn't set `PredictionMode.LL` on the parser, while the interpreter's `parseExpressionAsAntlrAST()` did. Without explicit LL mode, the ANTLR4 parser's default SLL prediction couldn't resolve the matchExpression alternative. The fix was to change the EXPRESSION parse start to use `mvelStart` (which has an EOF anchor that helps prediction) and add `setPredictionMode(PredictionMode.LL)` to the compiled path's parser setup. Both paths now share the same parser entry point and prediction mode.

A second issue surfaced in the transpiler: the reconstructed pattern string contains double quotes (`{ source: "aws.ec2" }`), and `StringLiteralExpr` in JavaParser stores the escaped value. Passing unescaped quotes produced generated Java like `"{ source: "aws.ec2" }"` — the quote inside the string terminated it prematurely. Escaping backslashes and quotes before creating the `StringLiteralExpr` fixed the generated code.

## What match() Opens Up

The language construct is the foundation for two features that follow:

The MVEL LSP can now provide syntax highlighting and completion inside `match()` bodies — the grammar parses structural patterns into proper AST nodes, so the LSP has position information and context for every field predicate. That work is tracked in mvel-lsp #44 and #45.

The Runner and REPL can evaluate `match()` expressions directly — users can test structural patterns interactively without writing Java. That's #830.

Further out, structural patterns in `switch` expressions (`case { field: pattern } ->`) are a natural extension of Java's pattern matching. The grammar is designed to accommodate that — `matchExpression` is an expression alternative, not a statement, so it composes with any expression context that the parser can disambiguate.
