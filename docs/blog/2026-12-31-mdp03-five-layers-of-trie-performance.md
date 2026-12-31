---
layout: post
title: "Five layers of trie performance"
date: 2026-12-31
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [event-matching, performance, radix-trie, allocation, data-structures]
series: event-ruler
---

# Five layers of trie performance

*Continues from [Beating Event Ruler: candidate narrowing](2026-12-31-mdp02-candidate-narrowing.md).*

The narrowing loop landed the matching engine at parity with AWS Event Ruler on multi-field patterns. What remained was the per-match overhead inside each subsystem call — HashMap lookups where array access would do, byte arrays allocated and thrown away on every match, subsystem calls that could be skipped entirely.

Five changes, stacked on top of each other, each small enough to reason about independently.

## Flat array for ASCII bytes

`TrieNode.children` was a `HashMap<Byte, TrieNode>`. Every byte lookup paid for hash computation, `Byte` boxing, and bucket traversal. For the dominant case — ASCII field values, which covers every EventBridge source string, every JSON field name, every HTTP path — there are only 128 possible values.

The fix: a `TrieNode[128]` array for bytes 0–127, with a lazily initialised `HashMap` overflow for high bytes (UTF-8 continuation bytes, which are negative in Java’s signed byte). Array index lookup is O(1) with no hashing or boxing. The signed-byte trick is the whole insight: `b >= 0` means ASCII, `b < 0` means overflow map.

## Compile-time subsystem routing

The narrowing loop checked all three subsystems — trie, field evaluators, alpha network — for every field. Most fields only have predicates in one subsystem. A field with just an exact-match predicate was still triggering a `fieldEvaluators.get()` and `alphaNetwork.containsMatch()` for no reason.

![Field-to-subsystem routing](images/subsystem-routing.svg)

We precompute an `EnumSet<Subsystem>` per field at `addPattern` time. The narrowing loop consults the set before each subsystem call. A trie-only field skips two subsystem checks per candidate per narrowing pass. The subsystem mapping falls out naturally from the predicate routing switch — a second switch expression maps `PredicateType` to `Subsystem` and adds to the per-field set.

## Eliminating per-match allocations

Three allocation sources on the hot path:

| Source | Allocation | Fix |
|--------|-----------|-----|
| `trie.match()` | Fresh `HashSet` per call | `matchInto()` — collect directly into caller’s set |
| `getBytes(UTF_8)` | New `byte[]` per trie call | `byte[]`-accepting overloads — convert once per field |
| `EventFlattener.flatten()` | Fresh `LinkedHashMap` per match | `flattenInto()` + `ThreadLocal` buffer in `EventMatcher` |

The `byte[]` overload matters most in `narrowCandidates`. The `removeIf` lambda calls `containsMatch()` once per surviving candidate — with the old code, each call did `String.getBytes()` on the same value. With 100 candidates, that was 100 identical byte arrays allocated and immediately discarded. Converting once outside the lambda and passing `byte[]` through eliminates all of them.

## Radix trie compression

The byte-per-node trie creates long chains of single-child nodes. `"aws.ec2"` produces 7 `TrieNode` objects, each carrying a 128-element array. With radix compression, that chain collapses to a single node with a 7-byte label.

![Trie before and after radix compression](images/trie-before-after.svg)

Insert splits nodes at divergence points. Adding `"aws.s3"` after `"aws.ec2"` splits the compressed node into an intermediate node (label `"aws."`) with two children (`"ec2"` and `"s3"`). Walk compares labels in bulk rather than chasing pointers byte-by-byte.

The lazy allocation stacks on top: leaf nodes and branch points with no rules skip allocating the 128-element ASCII array, the overflow map, and the rule sets entirely. A leaf node that terminates a compressed chain is just a `byte[]` label and a `HashSet` of rules — no children structure at all.

## Pluggable event parser

`EventMatcher` hardcoded Jackson’s `ObjectMapper` for JSON parsing. That’s two full allocations before a single predicate is evaluated — `readValue` builds the full Map tree, then `flatten()` builds a second `LinkedHashMap`.

We extracted an `EventParser` interface with a push-based shape:

```java
@FunctionalInterface
public interface EventParser {
    Map<String, Object> parse(String input,
                              BiConsumer<String, Object> fieldConsumer);
}
```

The parser pushes flattened `(fieldPath, value)` pairs to a consumer and returns the original event for where-clause evaluation. `JacksonEventParser` is the default — it parses to a Map, then walks the tree pushing flat pairs directly to the consumer without building an intermediate flat map. The return value gives the matching engine the original nested structure it needs for where-clause evaluation.

`EventMatcher.create()` still works unchanged. A new constructor and `create(EventParser)` overload accept custom parsers — Gson, Moshi, protobuf, Avro, whatever the caller has.

## What this opens up

The parser interface is the seam for a streaming JSON parser that never builds a Map at all — walk the JSON token stream, push field paths as they appear, narrow candidates as fields arrive. That would eliminate the last remaining per-match allocation in the string-input path. The matching engine already processes fields incrementally; the parser just needs to feed them one at a time instead of batch.
