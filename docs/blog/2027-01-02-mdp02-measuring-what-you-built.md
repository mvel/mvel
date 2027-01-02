---
layout: post
title: "Measuring What You Built"
date: 2027-01-02
entry_type: note
subtype: diary
projects: [mvel/mvel, mvel/mvel-lsp]
tags: [event-matcher, benchmarks, lsp, completion, performance]
series: event-ruler
---

# Measuring What You Built

Continued from [From HashSets to BitSets](2027-01-02-mdp01-from-hashsets-to-bitsets.md).

The event-ruler queue had two items left: LSP field name completion for match patterns, and a benchmark suite revision. The first was small. The second turned into a full coverage audit.

## Field names from the match target

When a user types inside `match(patient) { { ▌ } }`, the LSP should offer `name`, `age`, `address` — the fields of whatever `patient` resolves to. The infrastructure was already there from the structural pattern completion work: `CaretContext` classifies braces as `MATCH_PATTERN`, and `SemanticAnalyzer` resolves expression types. The missing piece was distinguishing where the caret sits inside the pattern.

![Caret position classification inside match patterns](images/match-field-name-completion.svg)

The previous code returned `FIELD_VALUE` for any position inside the inner braces. But there are two distinct positions: field-name (after `{` or `,`) and field-value (after `:`). The fix adds `FIELD_NAME` to `MatchPosition` and checks `previousTokenType()` — if the preceding token is `LBRACE` or `COMMA`, the user is at a field-name position and gets property names from the target type. After `:`, they get predicate keywords (`prefix`, `matches`) as before.

`matchTargetExpression()` extracts the text between `match(` and `)` using the same `textBetween` pattern that `targetBlock()` uses for `with`/`modify`. Then `scopeAt()` resolves its type and `MemberItems.propertiesOf()` returns the properties — the exact same pipeline that powers property completion in `with (patient) { ▌ }`.

Four tests cover the basics: properties at field-name position, properties after comma, resolved sub-expression type (`patient.address` → Address properties), and a negative test confirming `prefix`/`matches` don't appear at field-name position. Nested patterns (`{ addr: { ▌ } }`) need additional work — the inner brace after `:` is classified as `BLOCK`, not `MATCH_PATTERN`. That's filed as mvel-lsp#48.

## The per-call cache problem

While preparing for benchmarks, I looked at `MatchExpressionSupport.matches()` — the method the compiled `match()` expression calls on every evaluation. It was doing `ConcurrentHashMap.computeIfAbsent(patternString, ...)` on every single call. The pattern string is a compile-time constant baked into the generated evaluator class. After the first call, every subsequent call is a hash computation + volatile read + string comparison for an entry that's already there.

The proper fix is to have the transpiler generate a static field that holds the `EventMatcher` directly — zero per-call overhead. That requires threading field accumulation through the visitor and transpiler, which is real surgery. For now, a `ThreadLocal` fast path gives an identity check on the interned string literal (~6ns vs ~15ns for the full hash map lookup). The transpiler fix is filed as #840.

## The benchmark audit

The original benchmark suite compared MVEL's event matcher against Amazon Event Ruler across 7 scenarios. It was written before most of the optimisation layers landed — BitSet tracking, dynamic selectivity, radix trie, streaming parser. More importantly, it only covered one of the six predicate types (`EXACT`), with a mixed-predicates scenario throwing in some prefix, regex, and expression rules without isolating any of them.

I audited every `PredicateType` value against the benchmark coverage and found gaps everywhere.

![Benchmark coverage before and after](images/benchmark-coverage-matrix.svg)

`EXACT_OR` (alternation) had zero coverage. `PREFIX` was mixed in with other predicates and had no Event Ruler comparison — even though Event Ruler supports prefix matching. `REGEX` and `EXPRESSION` were mixed in but never isolated. Where clauses weren't benchmarked at all, which meant the streaming parser's flat-only fast path (skip Map construction when no rules have where clauses) was never measured.

The structural stress gaps were just as bad. The radix trie compression (#824) had no shared-prefix scenario — `LargeValues` used long strings but they didn't share prefixes. Dynamic selectivity (#819) was exercised by `ManyFields` but only with a natural ordering — no adversarial case where the most selective field was registered last. The BitSet work (#818) had `@Param(10000)` but nothing higher.

The expanded suite adds 9 new scenario groups with 20 new benchmark methods. Each missing predicate type gets its own isolated scenario. The structural optimisations get dedicated stress tests: 1000 URL rules with shared prefixes for radix, 9-field adversarial ordering for selectivity, and 10k–50k scaling for BitSet. Event Ruler gets a prefix comparison where it was missing one.

The `.mvel` language-level benchmark is a parity test. Both `exactMatch_api` and `exactMatch_mvel` use a single-rule EventMatcher with Map input. The only difference is the call path: direct `EventMatcher.match(Map)` vs compiled evaluator through `MatchExpressionSupport.matches()`. Any throughput gap is overhead to fix, not a trade-off to document.

`@Fork(0)` stays — `exec:java` can't set the classpath for forked JMH processes. The limitation is documented in `BENCHMARKS.md` alongside run instructions and fairness notes for each scenario.
