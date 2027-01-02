---
layout: post
title: "From HashSets to BitSets"
date: 2027-01-02
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matcher, performance, bitset, scriptengine]
series: event-ruler
---

# From HashSets to BitSets

Continued from [Closing the match() Loop](2027-01-01-mdp01-closing-the-match-loop.md).

The previous entry noted a ScriptEngine type inference issue — `Map.of()` returns a package-private `ImmutableCollections.Map1`, and `MvelScriptEngine.eval()` was using `getValue().getClass()` directly. The workaround was `new HashMap<>(Map.of(...))`. Turns out the fix already existed: `ClassUtils.publicType()` walks the type hierarchy to find the first public superclass or interface. `MvelRuntime` was already using it. The ScriptEngine just needed the same one-liner.

The more interesting work was inside the event matcher.

## The HashSet tax

The candidate-narrowing loop in `MatchingMachine.match()` was doing all its bookkeeping with `Set<R>`. Every trie node stored its rules as `HashSet<R>`. Every `seedCandidates()` call allocated a new `HashSet`. Every `narrowCandidates()` call ran `removeIf()` with a lambda that did `HashSet.contains()` — pointer-chasing through hash buckets per candidate, per field.

At 100 rules this is invisible. At 10,000 rules the HashSet operations start dominating: boxing overhead on every `computeIfAbsent`, poor cache locality from scattered heap objects, and `O(n)` iteration for set intersection when `retainAll()` gets involved.

![BitSet candidate tracking — before and after](images/bitset-candidate-tracking.svg)

The fix assigns each rule an integer index at `addPattern` time. A `Map<R, Integer>` and a `List<R>` give bidirectional lookup. Everything internal — trie nodes, alpha network, candidate tracking, where-clause filtering — works with `BitSet`. The `Set<R>` return type at the public API boundary stays unchanged; `bitSetToRuleSet()` maps indices back to rule objects at the very end.

`TrieNode` and `ByteTrie` lost their generic type parameter entirely. They never needed to know what `R` was — only its index. `BitSet.or()` replaces `addAll()` for collecting trie matches. `BitSet.andNot()` replaces `removeIf()` for narrowing. Both are word-level operations — a single AND or OR across 64 candidates at once.

## Dynamic field ordering

The static field ordering sorts by rule count per field at `addPattern` time — fields with fewer rules get evaluated first (most selective first). This is a good default, but it doesn't know about the actual event. Field A might have 10 rules while field B has 100, but if the event's value for B matches zero trie entries, evaluating B first eliminates all candidates immediately.

![Dynamic selectivity reordering at match time](images/dynamic-selectivity-reorder.svg)

The cheap lookahead: `ByteTrie.estimateSelectivity()` checks whether the trie root for a field has a child matching the first byte of the value. One array lookup. If there's no child path and no prefix rules on the root, this field will match zero rules — score it 0, evaluate it first. For fields where the trie has a path, or fields using expression/regex/alpha subsystems, fall back to the static rule count.

The reordering only kicks in when there are 3+ fields. Below that, the overhead of scoring and sorting isn't worth it — two fields means one seed and one narrow, and the order barely matters. An insertion sort on a 3–15 element array is the right tool.

I'd deferred both of these from the original #813 design because static ordering with HashSets was already hitting the 2x Event Ruler target. They're the kind of optimisation that matters as rule counts grow — the BitSet change is constant-factor at all scales, while dynamic reordering pays off specifically when events have fields that miss entirely.
