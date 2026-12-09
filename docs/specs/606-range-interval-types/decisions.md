# Design Decisions — #606 Range/Interval Types with Slice Syntax

## D1: Bracket-range syntax for collection slicing

**Choice:** Reuse `..` and `..<` range operators inside bracket expressions — `list[1..3]`, `list[1..<3]`
**Alternatives:**
- Python-style colon syntax (`list[1:3]`) — familiar to Python users but `:` conflicts with ternary inside brackets
- Kotlin-style method calls (`list.slice(1..3)`) — no grammar changes but verbose for an expression language
**Rationale:** Concise like Python, semantics match Kotlin's range model, no new operator needed — reuses existing `..`/`..<`
**Trade-offs:** Giving up Python familiarity for syntax consistency with the range operators
**Sources:** Kotlin stdlib (IntRange, slice()), Python slice semantics, issue #606
**Exploration:** quick
**Status:** captured

## D2: Omitted bounds in bracket-range expressions

**Choice:** Support `list[..3]`, `list[2..]`, `list[..]` — prefix and postfix range forms inside brackets
**Alternatives:**
- Require both bounds explicitly (`list[0..3]`, `list[2..list.size()]`) — simpler grammar, users must know length
**Rationale:** Makes slicing concise, matches Python's power (`list[:3]`, `list[2:]`), natural for an expression language
**Trade-offs:** Grammar needs prefix/postfix range forms in addition to binary range
**Sources:** Python slice syntax, Kotlin take()/drop()
**Exploration:** quick
**Status:** captured

## D3: From-end indexing — `^n` operator and `$` end-position value

**Choice:** Two complementary mechanisms instead of negative indexing:
- `^n` — unary prefix operator meaning "n from the end". `list[^1]` = last element, `^0` = end position (past last).
- `$` — end-position value inside brackets, supports arithmetic. `list[$-1]` = last, `list[$/2]` = middle.
- No negative indexing — `list[-1]` is arithmetic (subtract 1), not from-end. Accidental negatives throw instead of wrapping.
**Alternatives:**
- Python-style negative indexing (`list[-1]`) — familiar but `-0 == 0` gap with inclusive `..`; silently masks bugs when computed index goes negative
- Kotlin-style methods only (`.last()`, `.takeLast(n)`) — explicit but verbose
- `^n` only without `$` — handles common cases but can't express `list[$/2]` (middle element)
**Rationale:** Modern PL consensus favours explicit from-end operators over sign conventions. The `-0` problem is a real gap with MVEL's inclusive `..` semantics (Python avoids it only because end is exclusive). Accidental negative indices silently wrapping is a known bug source (cited by Rust, Swift, Nim design teams). `$` borrows from regex (end anchor) and D language (array end-position). `^n` is sugar for `$-n`.
**Trade-offs:** Less familiar to Python users; two new grammar constructs (`^` prefix operator, `$` contextual keyword)
**Sources:** C# `System.Index` / `^n` operator, D language `$` in slices, Nim `^n`, Rust/Swift safety rationale, regex `$` end anchor
**Exploration:** deep-analysis
**Status:** captured

## D4: Step inside bracket expressions

**Choice:** Support `list[0..<10 step 2]`, `list[.. step 3]` — step keyword works inside bracket slicing
**Alternatives:**
- Step only for standalone ranges/progressions, not inside brackets
**Rationale:** Completes the Python `list[::2]` equivalent. Grammar already needs `step` as contextual keyword for ranges. MVEL's `step` keyword is more readable than Python's cryptic double-colon.
**Trade-offs:** Grammar complexity inside brackets; rare use case
**Sources:** Python `list[start:stop:step]`
**Exploration:** quick
**Status:** captured

## D5: Return type — copy semantics

**Choice:** Slices return a new list (copy), not a view
**Alternatives:**
- Return Java's `subList()` view — zero-copy, efficient, but mutations propagate to original
**Rationale:** Safe and predictable for an expression language. Avoids surprising mutation side-effects. Matches Python semantics.
**Trade-offs:** Slight allocation cost from copying
**Sources:** Python list slicing (always copies), Java subList (view)
**Exploration:** quick
**Status:** captured

## D6: String slicing

**Choice:** Strings support the same slice syntax as lists — `"hello"[1..3]` returns `"ell"`
**Alternatives:**
- Strings only use `.substring()` — no bracket slicing for strings
**Rationale:** Consistent, natural, very useful for text processing. Strings are char sequences — same semantics apply.
**Trade-offs:** None significant — transpiles to standard `substring()` calls
**Sources:** Python string slicing
**Exploration:** quick
**Status:** captured

## D7: Slice assignment

**Choice:** Support `list[1..3] = otherList` to replace a range of elements
**Alternatives:**
- Read-only slices only — no assignment through slice expressions
**Rationale:** Completes the Python-equivalent feature set. Useful for data manipulation in an expression language.
**Trade-offs:** Significant transpiler complexity — needs `subList().clear()` + `addAll()` or similar lowering
**Sources:** Python slice assignment (`list[1:3] = [10, 20, 30]`)
**Exploration:** quick
**Depends on:** D5 (copy semantics — assignment replaces, doesn't affect copies already taken)
**Status:** captured

## D8: Negative step reverses

**Choice:** Negative step reverses the slice — `list[.. step -1]` reverses, `list[.. step -2]` every other reversed
**Alternatives:**
- Step must be positive; use separate `.reversed()` call
**Rationale:** Matches Python convention (`list[::-1]`). Users expect this. Direction is implicit from sign.
**Trade-offs:** Overloads the step concept (stride + direction)
**Sources:** Python `list[::-1]`
**Exploration:** quick
**Status:** captured

## D9: Inclusive end semantics for `..`

**Choice:** `list[1..3]` is inclusive — returns elements at indices 1, 2, 3. Use `..<` for exclusive end.
**Alternatives:**
- Exclusive end by default (Python/Java subList style)
**Rationale:** Consistent with range semantics (`5m..10m` includes `10m`). Matches Kotlin convention. `..<` available for exclusive when needed.
**Trade-offs:** Diverges from Python's exclusive-by-default and Java's `subList(from, toExclusive)`
**Depends on:** D1 (bracket-range syntax)
**Sources:** Kotlin range semantics (1..3 = [1,2,3]), Python exclusive convention
**Exploration:** quick
**Status:** captured

## D10: Keep both `^n` and `$`

**Choice:** Keep both `^n` (from-end operator) and `$` (end-position arithmetic). `^n` is sugar for `$-n`.
**Alternatives:**
- `$` only — one construct, D-language precedent, subsumes `^n`
- `^n` only — common case only, can't express `$/2`
**Rationale:** Each reads naturally in its context. `list[^1]` is more readable than `list[$-1]` for the common case. `list[$/2]` enables arithmetic that `^n` can't express. Pre-release — can drop one later if the redundancy proves confusing.
**Trade-offs:** Two constructs for overlapping purposes; slightly larger learning surface
**Sources:** Decision review R1-05 raised redundancy concern; decision to keep both is deliberate
**Exploration:** deep-analysis
**Status:** captured

## D11: Keep slice assignment

**Choice:** Keep `list[1..3] = otherList` despite tension with copy semantics (D5)
**Alternatives:**
- Drop slice assignment, use `modify{}` in Drools consequences
**Rationale:** MVEL is used outside Drools too. Completes Python equivalence. Pre-release — can drop later if it causes problems. D5 (copy on read) and D7 (mutate via assignment) serve different use cases; the original list is mutable, copies taken earlier are independent.
**Trade-offs:** Transpiler complexity; mutation via slice syntax may surprise users expecting copy-safety
**Sources:** Decision review R1-09; user decision to keep
**Exploration:** quick
**Depends on:** D7
**Status:** captured

## D12: Range<T> type design

**Choice:** `Range<T>` is a sealed interface with factory methods. General-purpose factory requires `T extends Comparable<T>`. Overloaded factories for `Quantity<D>` and `Point<D>` use SI-value comparison. API: `contains()`, `intersects()`, `union()`, `intersection()`, `isEmpty()`.
**Alternatives:**
- Delegate to Guava Range / Eclipse Collections Interval
**Rationale:** MVEL needs dimension-aware ranges that Guava can't express. Keep the type simple and self-contained.
**Trade-offs:** Reimplements interval logic that exists in Guava, but with unit-awareness that Guava can't provide
**Sources:** Guava Range, decision review R1-13
**Exploration:** quick
**Status:** captured

## D13: Array slicing returns arrays, not lists

**Choice:** `int[] arr; arr[1..3]` returns `int[]` via `Arrays.copyOfRange()`. Primitive arrays stay primitive — no boxing. Slice assignment not supported for arrays (fixed length).
**Alternatives:**
- Return `List<Integer>` (requires boxing)
- Don't support array slicing (only lists)
**Rationale:** Consistent — bracket access on arrays returns array elements, bracket slicing on arrays returns arrays. No surprise boxing.
**Trade-offs:** Separate rewriter path for array vs list slicing
**Sources:** Decision review R1-15
**Exploration:** quick
**Status:** captured

## Future concern: OOPath integration

Slicing inside OOPath expressions (`/orders[1..3]/items`) will need integration when OOPath is implemented. Not designed for now — noted as forward compatibility concern.
