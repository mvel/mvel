---
layout: post
title: "Structural patterns meet trie performance"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matching, trie, alpha-network, structural-patterns, design]
series: event-ruler
---

# Structural patterns meet trie performance

AWS Event Ruler matches 220K events per second by compiling rules into a byte-level trie. It's fast because every rule merges into a single automaton — matching time depends on the event value's length, not the rule count. But its expressiveness stops at pattern primitives. No cross-field conditions. No computed values. No collection comprehension. No `c-count > d-count`.

I wanted to see if MVEL could deliver the same trie throughput while adding the expression power it already has. The question wasn't whether MVEL could be faster — it was whether structural pattern matching could be a native MVEL language feature, not a bolted-on library.

## The design insight

The original plan was to parse Event Ruler's JSON rule format and add MVEL expressions later. But exploring the syntax space surfaced a better idea: if MVEL supports structural patterns that look like JSON, there's no need for a separate rule format at all. The pattern IS the data shape:

```mvel
match(event) {
  { source: "aws.ec2",
    detail: {
      state: "running" | "initializing",
      cpuUtilization: value > 90.0
    }
  } where detail.cpuUtilization + detail.memoryUtilization > 160
}
```

The curly braces mirror the document hierarchy. Field predicates are MVEL expressions with `value` bound to the field. The `where` clause is a full MVEL expression over the event. One language, not two. The rule looks like the data it matches.

This matters because MVEL already navigates hierarchical data via OOPath and traits. A structural pattern can include collection filtering (`items./[status == "backorder"]`), recursive descent (`..severity`), and computed aggregation — none of which Event Ruler can express.

![Event matcher architecture](images/event-matcher-architecture.svg)

## What the engine looks like

The matching machine has three subsystems, each handling a different predicate class:

**ByteTrie** handles string discrimination — exact match and prefix. All rules merge into a single trie per field. Matching walks the bytes once; the number of rules is irrelevant. This is the same fundamental approach as Event Ruler's `ByteMachine`.

**Alpha network** handles per-field numeric constraints. `NumericRangeNode` supports greater-than, less-than, between, and equality comparisons. Each field value flows through its constraint nodes independently.

**Expression nodes** handle anything the first two can't — arbitrary MVEL predicates compiled via `InterpretedEvaluator`. These evaluate last, only on events that survived trie and alpha filtering.

A `PatternParser` (recursive descent, hand-written) parses the structural pattern syntax into a `StructuralPattern` model. The `MatchingMachine` routes each field predicate to the appropriate subsystem. At match time: trie matches, alpha evaluates, expression nodes filter, `where` guards run on survivors.

## The honest benchmark

I initially benchmarked our trie against pre-parsed Java Maps and reported "11x faster than Event Ruler." That comparison was meaningless — Event Ruler's published 220K number includes JSON parsing; ours was just a trie walk on maps.

The head-to-head benchmark feeds identical JSON strings and equivalent rules into both engines in the same JVM:

| Scenario | MVEL | Event Ruler | Ratio |
|----------|------|-------------|-------|
| Exact match, 100 rules | 1.5M/sec | 1.7M/sec | 0.92x |
| Exact match, 1000 rules | 2.8M/sec | 2.7M/sec | 1.04x |
| Multi-field, 101 rules | 228K/sec | 1.4M/sec | 0.16x |

Single-field exact match: parity. The trie architecture is fundamentally the same — both are O(value-length). Multi-field matching: we're 6x slower. Event Ruler's intersection logic is tighter than our naive match-count approach. That's the gap to close.

The scaling test confirms the architecture works: 100 rules vs 10,000 rules gives a 1.11x ratio. Rule count doesn't affect matching time. The trie does its job.

## Where match() sits with DRLX

The design exploration surfaced an important relationship. DRLX — the redesigned Drools Rule Language — will also use OOPath and MVEL expressions. Its rules are comma-separated OOPath bindings with group operators (`not`, `exists`, `accumulate`, `or`) and support recursion via parameterised named rules.

`match()` and `rule` share the same substrate — OOPath predicates, MVEL expressions, `modify`/`with` — but serve different purposes. `match()` is single-event structural matching compiled into a trie + alpha network. `rule` is multi-fact pattern matching with joins, compiled into RETE/PHREAK. Someone starts with `match()` for event filtering and graduates to `rule` when they need joins, negation, or transitive reasoning.

![Pattern matching continuum](images/event-matcher-continuum.svg)

One syntax tension surfaced: DRLX's root navigation into working memory collections. Bare `/things` conflicts with MVEL's division operator. The `./` OOPath operator works after property names (`items./[pred]`) but reads poorly as a root navigator. How DRLX solves this is an open question — but `match()` doesn't depend on the answer.

## Hardening: field-level counting and regex safety

The spike review surfaced two structural issues, both fixed in the same session.

**Match counting was predicate-level, not field-level.** The `MatchingMachine` counted how many predicate slots each rule filled, then compared against `ruleFieldCount` (the total number of predicates). This worked by coincidence — the trie returns a `Set`, so a rule appears at most once per field query. But if a rule registers both a prefix and an exact match on the same field, the trie deduplicates the result to one entry. The count says 1; the required count says 2; the rule doesn't match. False negative.

The fix tracks *which fields matched* per rule (`Map<R, Set<String>>`), not *how many predicate slots fired*. A rule matches when its matched fields cover all its required fields. This is correct regardless of how many predicates target the same field or how many subsystems contribute matches.

![Field-level counting before and after](images/event-matcher-field-counting.svg)

**Regex patterns were built via string concatenation into MVEL expressions.** The code constructed `value.matches("` + regex + `")` and compiled it as an MVEL expression. If the regex contained a double quote, the concatenated expression was malformed. A new `RegexNode` compiles `java.util.regex.Pattern` directly — no MVEL expression compilation, no injection vector.

Both fixes are small but structural: the counting change makes multi-field AND correct by design rather than by coincidence, and the regex change eliminates an entire class of injection.

## What's next

The spike proves the architecture. Exact-match throughput is at parity with Event Ruler; the multi-field AND performance gap (6x slower) is the top priority for Phase 2 — the `HashMap` boxing, `HashSet` allocation per trie query, and lack of early termination are the cost drivers. OOPath integration will add collection comprehension and recursive descent — the capabilities Event Ruler can't reach.
