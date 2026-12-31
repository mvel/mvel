# Multi-field AND optimisation — design spec

**Issue:** mvel/mvel#813
**Branch:** issue-813-multi-field-and-opt
**Date:** 2026-12-31

## Problem

The event matcher is ~8x slower than AWS Event Ruler on multi-field rules (110K/sec vs 857K/sec on 101 two-field rules). Single-field exact match is at parity, confirming the trie works — the bottleneck is the AND intersection logic in `MatchingMachine.match()`.

Root cause: the match loop is event-driven. It iterates every event field, queries all three subsystems (trie, alpha, expression), builds `Map<R, Set<String>> matchedFields` by accumulating per-rule field matches, then scans the entire map checking `matched.containsAll(required)`. No early termination, no field ordering, and each subsystem allocates a fresh `HashSet<R>` per call.

In the benchmark: 101 rules require `{source, detail.state}`. The event has 3 fields. Field `detail.state=running` matches all 101 rules. 100 non-matching rules each get a HashSet allocated, a field added, then fail containsAll. All work wasted.

## Design

Three reinforcing changes to `MatchingMachine`:

### 1. Reverse index and selectivity ordering

At `addPattern` time, build:

- `fieldToRules: Map<String, Set<R>>` — which rules require each field (reverse of `ruleFields`)
- `orderedFields: String[]` — fields sorted by ascending `fieldToRules.get(field).size()` (most selective first)
- Recompute `orderedFields` lazily (dirty flag set by `addPattern`, recomputed on first `match` after)

### 2. Rule-structure-driven match loop

Replace the current event-field iteration in `match()`:

```
candidates = null

for each field in orderedFields:
    value = flatEvent.get(field)

    if value is null:
        // Event lacks this field — eliminate all rules requiring it
        if candidates is null:
            candidates = new HashSet<>(allRules)
        candidates.removeAll(fieldToRules.get(field))
        if candidates.isEmpty(): return Set.of()
        continue

    if candidates is null:
        // First field with a value — seed candidates from subsystem matches
        candidates = seed(field, value)
        if candidates.isEmpty(): return Set.of()
    else:
        // Narrow candidates through subsystems
        trie.retainMatching(field, value, candidates)
        if candidates.isEmpty(): return Set.of()
        retainAlphaMatching(field, value, candidates)
        if candidates.isEmpty(): return Set.of()
    end

// Where clause evaluation on survivors (unchanged logic, smaller input)
return applyWhereGuards(candidates, originalEvent)
```

Only visits fields that at least one rule references. Skips irrelevant event fields entirely. Short-circuits the moment candidates is empty.

### 3. Push candidates into subsystems

**ByteTrie** — new method:

```java
void retainMatching(String fieldPath, String value, Set<R> candidates)
```

Walks the byte trie for `fieldPath`/`value`, collects matching rules into a local set, then removes from `candidates` any rule that (a) requires this field via trie and (b) is not in the match set. Avoids allocating and returning an intermediate HashSet.

The existing `match()` method is retained for the seed step (first field, no candidates yet).

**Alpha / fieldEvaluators** — new method on MatchingMachine:

```java
void retainAlphaMatching(String fieldPath, Object value, Set<R> candidates)
```

For `fieldEvaluators`: iterates nodes for the field, but only evaluates nodes whose rule is still in `candidates`. Removes candidates that fail evaluation.

For `alphaNetwork`: same pattern — `alphaNetwork.retainMatching(fieldPath, value, candidates)`.

Subsystems become filters on the candidate set rather than producers of full result sets.

### 4. Dead code cleanup

Remove orphaned methods and fields that duplicate tracking already done in `MatchingMachine`:

- `ByteTrie.matchAll()` — never called
- `ByteTrie.ruleFields` — duplicates `MatchingMachine.ruleFields`
- `ByteTrie.getFieldsForRule()` — only consumer of `ByteTrie.ruleFields`
- `AlphaNetwork.evaluateAll()` — never called
- `AlphaNetwork.ruleFields` — duplicates `MatchingMachine.ruleFields`
- `AlphaNetwork.getFieldsForRule()` — only consumer of `AlphaNetwork.ruleFields`

## Seeding strategy

The seed step (first field) uses the existing `trie.match()` and `alphaNetwork.evaluate()` methods to produce the initial candidate set. This is the only allocation in the hot path — one HashSet containing the matching rules for the most selective field.

For the benchmark: field `source` with value `aws.ec2` seeds with `{target}` — 1 element. All subsequent fields narrow this set. Total allocations: 1 HashSet with 1 element.

## Field ordering correctness

After iterating all entries in `orderedFields`, every surviving candidate has had every one of its required fields checked:

- If the event had a value for a required field → the candidate was verified against the subsystem
- If the event lacked a required field → the candidate was eliminated in the null-value branch

This is correct because `orderedFields` contains every field that any rule references. No field is skipped.

## Where clause handling

Where clauses are evaluated after the narrowing loop, only on survivors. The logic is unchanged from the current implementation — iterate `whereNodes`, check if the survivor's rule is in the where result set. The input set is now much smaller.

## Scope

**In scope:**
- `MatchingMachine` — rewrite `match()`, add reverse index and ordering
- `ByteTrie` — add `retainMatching()`, remove dead code
- `AlphaNetwork` — add `retainMatching()`, remove dead code
- Existing tests — must pass unchanged (correctness regression gate)
- Benchmark — must show improvement toward 2x target

**Out of scope (filed as future issues):**
- BitSet-based rule tracking (#818)
- Dynamic per-event selectivity reordering (#819)
- NameState-style compiled automaton (architectural change, not needed for target)

## Acceptance criteria

- Multi-field benchmark within 2x of Event Ruler (currently ~8x)
- Single-field performance not regressed
- Scaling test (100 vs 10,000 rules) ratio still < 3x
- All 71 existing tests pass

## References

- MatchingMachine.java — current match loop (lines 66-126)
- ByteTrie.java — current match method (lines 36-56), dead matchAll (lines 58-79)
- AlphaNetwork.java — current evaluate (lines 20-29), dead evaluateAll (lines 31-52)
- EventMatcherBenchmarkTest.java — head-to-head multi-field benchmark (lines 88-124)
- AWS Event Ruler README — NameState graph, candidate sub-rule threading
- Fabricates/Matcher — forest-based indexing, dimension selectivity ordering
- Inngest blog — predicate-indexed candidate intersection
- Work notes 2026-12-31 — dead code identified in review
- #818 — deferred: BitSet-based rule tracking
- #819 — deferred: dynamic per-event selectivity reordering
