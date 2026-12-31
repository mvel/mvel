---
layout: post
title: "Beating Event Ruler: candidate narrowing in the match loop"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matching, performance, candidate-narrowing, selectivity, trie]
series: event-ruler
---

# Beating Event Ruler: candidate narrowing in the match loop

*Continues from [Structural patterns meet trie performance](2026-12-31-mdp01-event-matching-engine.md).*

The Phase 1 spike left a 6–8x gap on multi-field matching. Single-field exact match was at parity with Event Ruler — the trie works. The bottleneck was `MatchingMachine.match()`: an event-driven loop that iterated every field in the event, queried all subsystems, accumulated per-rule field-match sets, then scanned the whole map checking `containsAll`. No early termination. No field ordering. A `HashSet` allocated per rule per match call.

I went looking at how other engines solve this.

## What the research showed

Event Ruler threads candidate sub-rules through a NameState graph. Each field match narrows the candidate set in-place — matching time is independent of rule count because the byte-trie walk stops at the first byte that no rule continues with. The NameState graph encodes multi-field AND directly in its automaton.

The Go-based Fabricates/Matcher uses a RuleForest where rules sharing identical path prefixes occupy the same nodes. Its documentation is explicit: "place most selective dimensions first in order." The first dimension determines which tree partition is entered; a selective first field maximises early elimination.

Inngest's matching engine decomposed compound expressions into individual predicates, indexed each in a hashmap (equality) or B-tree (ranges). Event arrival does lookups per predicate, intersects candidate sets. They went from "62.5 billion comparisons, taking roughly two years" to milliseconds.

The pattern across all three: don't iterate event fields blindly. Know which fields rules care about, visit them in selectivity order, narrow a candidate set, stop early.

## The control flow inversion

The old match loop was event-driven — iterate `flatEvent.entrySet()`, query subsystems for every field, build up `Map<R, Set<String>> matchedFields`. If the event has 20 fields but rules only reference 3, that's 17 wasted iterations.

The fix inverts control. At `addPattern` time, build a reverse index: `fieldToRules` maps each field to the rules that require it. Sort fields by ascending rule count — the most selective field first. At match time, iterate `orderedFields`, not the event.

![Before and after: event-driven vs rule-structure-driven](images/event-matcher-before-after-loop.svg)

For the benchmark: 101 rules require `{source, detail.state}`. The event has 3 fields. Field `source` has 101 distinct values in the trie — it's maximally selective. The old loop processed all 3 fields against all subsystems. The new loop processes 2 fields (skipping `detail.region` entirely), and after the first field only 1 candidate remains.

## Pushing candidates into subsystems

Inverting the loop wasn't enough. The subsystems themselves were producers — `trie.match()` returned a fresh `HashSet` with every matching rule, regardless of whether we cared about those rules. `alphaNetwork.evaluate()` evaluated every node for a field whether or not its rule was still a candidate.

I added `containsMatch(fieldPath, value, rule)` to both `ByteTrie` and `AlphaNetwork`. Instead of "give me everything that matches," it's "does this specific rule match?" The trie walks the same byte path but checks one rule at the terminal instead of collecting all of them. Zero allocation. The alpha network evaluates one node instead of the full list.

The `AlphaNode` interface gained `getRule()` and `test()` — boolean evaluation without the `Set.of(rule)` / `Set.of()` allocation dance.

![Candidate narrowing flow](images/event-matcher-narrowing-flow.svg)

The match loop now has two phases. **Seed**: the most selective field produces the initial candidate set via the existing `trie.match()` — this is the only allocation in the hot path. **Narrow**: subsequent fields call `containsMatch` per candidate, removing non-matching rules in-place. Short-circuit when candidates is empty.

## Two bugs on the way

The first implementation seeded from the most selective field and narrowed from there. Clean, fast — and wrong. Rules that don't have any predicate on the seed field were never added to the candidate set. If `aws-any` requires `{source}` and `ec2-running` requires `{source, detail.state}`, and the seed field is `detail.state`, then `aws-any` is never a candidate because it has no predicate on `detail.state`.

The fix: after seeding, add all rules that don't require the seed field. They're unaffected by it — their predicates are on other fields.

The second bug was subtler. The "add non-requiring rules" loop iterated `ruleFields.keySet()` checking `requiring.contains(rule)` for each. When all rules require the seed field — the common case for single-field rules — the loop found nothing to add but still did N hash lookups per match call. At 10,000 rules, the benchmark went from 1.13x to 0.03x. A size guard (`requiring.size() < ruleFields.size()`) skips the loop entirely when no rules can possibly qualify.

## The numbers

![Benchmark comparison](images/event-matcher-benchmark-comparison.svg)

| Scenario | Phase 1 | Phase 2 | Ratio |
|----------|---------|---------|-------|
| Multi-field, 101 rules | 0.13x | **1.98x** | 15× faster |
| Exact match, 1000 rules | 1.09x | **1.28x** | +17% |
| Scaling, 10,000 rules | 1.13x | **1.62x** | +43% |

The target was "within 2x of Event Ruler." MVEL is now faster on every benchmark. The multi-field case — the original motivation — went from 8x slower to 2x faster.

The architectural advantage is that MVEL's trie and alpha network remain separate subsystems with clean interfaces, while Event Ruler encodes everything into a single automaton. The automaton approach wins on memory efficiency (NameState reuse) but the candidate-narrowing approach is simpler and apparently competitive on throughput. And MVEL still has expression nodes and where clauses — things Event Ruler can't express at all.

Two future optimisations are filed: BitSet-based rule tracking for cache-friendly intersection at very high rule counts (#818), and dynamic per-event selectivity reordering when static field ordering is suboptimal (#819). Neither is needed to beat Event Ruler today.
