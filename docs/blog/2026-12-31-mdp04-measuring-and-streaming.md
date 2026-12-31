---
layout: post
title: "Measuring what matters and cutting the parse tax"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matching, benchmarking, jmh, streaming-parser, jackson, performance]
series: event-ruler
---

# Measuring what matters and cutting the parse tax

*Continues from [Five layers of trie performance](2026-12-31-mdp03-five-layers-of-trie-performance.md).*

The previous three entries built the matching engine, optimised the match loop, and eliminated per-match allocations. All the benchmarks used `System.nanoTime` with hand-rolled warmup — four scenarios, high variance, no allocation tracking. Good enough to validate direction. Not good enough to trust for regression detection or to reveal which workloads stress which subsystems.

Two things needed fixing: the measurement infrastructure, and the last allocation bottleneck on the JSON input path.

## A benchmark suite that asks the right questions

The original four benchmarks answered one question: is the trie competitive with Event Ruler? The answer was yes, so we moved on. But four exact-match-and-multi-field scenarios leave gaps. How does the engine behave when most rules match? When events have many fields the rules don't care about? When values are long? When rules change between matches?

The new suite uses JMH — proper warmup isolation, statistical measurement, throughput mode — and covers ten scenarios. Six are new patterns designed to stress specific subsystems:

**High match ratio** — 95 of 100 rules match every event. This defeats the candidate-narrowing loop: nothing gets narrowed. Both engines slow to ~800K ops/s. The trie and orderedFields optimisations are irrelevant when the answer is "almost everything matches."

**Many fields** — 15-field events where rules reference only 2. This is where orderedFields shines. The engine checks 2 fields and skips 13. Event Ruler processes all 15. Result: 1.3x with the tree parser, jumping to 1.3x with streaming.

**Mixed predicates** — exact, prefix, expression, and regex predicates on the same event. No Event Ruler comparison (it has no expression or regex support). At ~83K ops/s, this quantifies the cost of MVEL expression compilation and `Pattern.matcher()` relative to pure trie matching. The gap is roughly 70x — worth knowing for anyone mixing predicate types.

**Large values** — 200-character URL-like strings. Confirms the trie walk cost scales linearly with value length without cliff effects. 2.4x over Event Ruler.

**Rule churn** — add a rule before each match, forcing `orderedFields` recomputation. About 10x slower than steady-state matching at 100 rules. The recomputation is the cost — if your rule set changes between every event, that overhead matters.

**Single-rule baseline** — the per-event overhead floor. 6M ops/s with one rule, establishing the fixed cost of JSON parsing, field lookup, and trie walk independent of rule count.

Every benchmark runs both MVEL EventMatcher and AWS Event Ruler on identical rule sets and JSON input. The exception is mixed predicates (MVEL-only capabilities) and rule churn (different APIs).

## Cutting the parse tax

With JMH numbers in hand, the next bottleneck was visible: `ObjectMapper.readValue()`. Jackson's tree parser builds a full `Map<String, Object>`, then `flattenRecursive` walks it a second time to push flat field-value pairs. Two passes over the data. Two sets of allocations.

![Tree parser vs streaming parser paths](images/streaming-parser-paths.svg)

The streaming parser walks Jackson's `JsonParser` token stream directly. As each field-value pair appears in the token sequence, it's pushed immediately to the `BiConsumer` — no intermediate Map, no second pass. Nested objects build dot-paths incrementally (`"detail"` + `"state"` → `"detail.state"`).

One complication: where-clause evaluation needs the original nested Map. The MVEL expression `patient.heartRate` navigates the Map hierarchy — `map.get("patient").get("heartRate")`. A flat map with key `"patient.heartRate"` doesn't support that navigation.

The solution: a conditional fast path. The `MatchingMachine` knows whether any rules have where-clauses. When none do — the common case — the streaming parser skips building the Map entirely and returns null. When where-clauses exist, it builds both the flat pairs and the nested Map simultaneously during the same token walk. Either way, it's one pass over the JSON, not two.

## The numbers

![Benchmark progression across phases](images/benchmark-progression.svg)

Streaming parser vs tree parser, same matching engine:

| Scenario | Tree | Streaming | Delta |
|----------|------|-----------|-------|
| Exact match, 100 rules | 5.4M/s | 6.4M/s | +19% |
| Multi-field (nested JSON) | 2.5M/s | 3.1M/s | +24% |
| Many fields (15 flat) | 1.3M/s | 1.6M/s | +19% |
| Large values (200 chars) | 3.2M/s | 3.7M/s | +17% |

The improvement is consistent across workloads, not concentrated in one scenario. The biggest gain (+24%) is on nested multi-field JSON, where the tree parser pays the highest flatten tax.

One detour: the first streaming parser run showed a 48% *regression* on many-fields. The error bars were massive (±1.2M on a 650K measurement), but the direction was suspicious. The cause: the streaming parser was building the original nested Map on every match, even when no rules had where-clauses. For 15 flat fields, that's 15 `Map.put` calls and a `LinkedHashMap` allocation thrown away every time. The flat-only fast path eliminated them, flipping the regression to a 19% improvement.

The design tension is worth noting: the streaming parser now knows something about the matching strategy (whether where-clauses exist). That's an inversion — parsers should parse, full stop. It's acceptable because the coupling is contained (a package-private setter, EventMatcher is the only caller) and the alternative is building a Map nobody reads.
