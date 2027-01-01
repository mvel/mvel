---
layout: post
title: "Closing the match() Loop"
date: 2027-01-01
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matcher, runner, grammar, antlr, parser]
series: event-ruler
---

# Closing the match() Loop

The previous session built `match()` as a first-class MVEL expression — ANTLR grammar, visitor, interpreter, transpiler, TCK. But a language construct that only works inside the compiler's own test harness isn't done. This session closes the loop: runner integration, keyword unreserving, and a parse entry point question that had been left open.

## Two paths, one missing dependency

`match()` has two runtime paths. The interpreter calls `StructuralPatternEvaluator` directly — it lives in mvel3-core, already transitive through the runner's dependency on mvel3-compiler. The compiled path is different: `MatchExpressionConverter` transpiles `match(event) { ... }` into a call to `org.mvel3.eventmatcher.MatchExpressionSupport.matches()`, which lives in mvel3-event-matcher. That module wasn't in the runner's dependency tree.

![match() expression — two runtime paths](images/match-runner-integration.svg)

Without the dependency, any compiled `match()` expression would blow up with `ClassNotFoundException` at runtime. The fix is one line in the runner's `pom.xml` — add mvel3-event-matcher. But the interesting part is why it was missing: the runner was built before `match()` existed as a language construct. The compiled code generation for `match()` references a class the runner never needed until now.

We hit a second surprise writing the ScriptEngine tests. `engine.put("event", Map.of("source", "aws.ec2"))` fails at compile time because `Map.of()` returns `java.util.ImmutableCollections.Map1` — a package-private class. `MvelScriptEngine.eval()` uses `entry.getValue().getClass()` for type inference, so the transpiled code tries to reference `Map1` directly. The TCK avoids this by declaring all variables as `Object.class` via `Declaration.of()`. The ScriptEngine tests use `new HashMap<>(Map.of(...))` instead — a correct workaround, though the underlying type inference limitation in the ScriptEngine is worth noting.

## Unreserving `match`

Adding `MATCH_KW` to the ANTLR lexer without adding it to the `infixIdentifier` grammar rule had an unintended side effect: `match` became a reserved keyword. Any existing code using `match` as a variable name, method name, or field name would break. Pre-release maturity reduces urgency, but `match` is a common name in Java code — it had to go into `infixIdentifier`.

The question was whether disambiguation would still work. The `matchExpression` alternative uses a semantic predicate — `{_input.LT(1).getType() == MATCH_KW}?` — to gate parsing. With LL prediction mode, the parser looks ahead past the `MATCH_KW` token: if `(expression) { structuralPattern }` follows, it's a match expression. If `= 5` or `+ 1` follows, `MATCH_KW` falls through to the `identifier` rule.

![MATCH_KW disambiguation via semantic predicate](images/match-keyword-disambiguation.svg)

The fix is one line in the grammar. The test is two parameterized TCK cases: `match` used as a variable name (`"value=" + match` where `match` is `"yes"` → `"value=yes"`), and a regression guard confirming `match(event) { ... }` still evaluates correctly in both compiled and interpreted modes.

## The parse entry point question

Issue #832 asked whether changing `Antlr4ParseStart.EXPRESSION` from `Mvel3Parser::expression` to `Mvel3Parser::mvelStart` was intentional. The original `expression` rule parsed a bare expression with no EOF anchor — ANTLR would silently stop at the first unusable token and return a partial parse. `mvelStart` has three alternatives: a block, multiple block statements, or a single expression with an optional semicolon and an EOF anchor.

The broader scope is correct. Single expressions match the `mvelExpression SEMI? EOF` alternative and return an `Expression` node — identical behaviour. The EOF anchor is strictly better: it rejects partial parses that `expression` would silently accept. The change was needed for `match()` because SLL prediction couldn't handle the semantic predicate; LL mode with `mvelStart` resolves it.

The only documentation gap was a stale comment in `Antlr4MvelParser.parse()` that said "the expression and block rules have no EOF anchor" — true for block, no longer true for EXPRESSION via mvelStart.

## What this closes

The event-matcher queue is at 15 of 18 items done. The three items this session completed — runner integration, keyword fix, parse start verification — were the last language-integration work. What remains: deferred performance items (#818, #819) and the newly filed benchmark migration (#836). The engine itself is complete. `match()` works end-to-end: grammar to transpiler to runner to ScriptEngine.
