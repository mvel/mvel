# Work Notes — mvel/mvel#609: type-safe tuples

## 2026-12-10 — Session 1

### Status
Not started. This item was activated when #617 was marked done. No work has been done on tuples.

### What was completed this session
Three currency transpiler follow-ups to #608, all done:
- **#615** — CurrencyOps.convert() return type resolution: added imports for simple names, cached known resolved types in an IdentityHashMap for synthetic AST nodes
- **#616** — Hash-tag disambiguation precedence: verified existing code already enforces currency-first precedence, added regression tests with collision fixtures (PH currency + RateModifiers.ph)
- **#617** — Compile-time cross-currency addition error: added extractCurrencyAlias to OverloadRewriter, throws at transpile time for provably different currencies, passes through for dynamic/unknown sources

### What's next
#609 — type-safe tuples. No investigation has been done yet. Start fresh.

### Context for next session
The OverloadRewriter and MVELToJavaRewriter were modified this session. Key additions:
- `knownResolvedTypes` IdentityHashMap on MVELToJavaRewriter — caches types for programmatically created nodes
- `extractCurrencyAlias()` on OverloadRewriter — extracts concrete currency from expression
- `isCurrencyQuantityType()` on OverloadRewriter — checks if a ResolvedType is Quantity<Currency>
- `leftType` added to OverloadRewriter.Holder

All branches are stacked: issue-615 → issue-616 → issue-617. Done items land at work-end.

## 2026-12-11 — Session 2 (Design)

### Status
Design complete. No implementation yet. Branch not created.

### What was completed this session
Full design session for MVEL3 language evolution — the "Pizza Principle" (strict Java superset, add syntax only where Java has gaps). Decisions made:

**Tuples (#609):**
- Syntax: `(a, b, c)` for creation, `var (a, b, _) = tuple` for destructuring
- Generic `TupleN<A,B,C>` by default, with interned signature key per instance
- Lazy reification via TupleTypeRegistry — concrete records generated on demand only when needed (instanceof, pattern matching)
- Signature keys are static final constants, known at compile time

**Collection unification (#622):**
- `[a, b, c]` is a unified creation literal — target type decides representation
- `var x = [a, b]` → `List<T>` (default)
- `var[] x = [a, b]` → `T[]` (array)
- `[T]` is MVEL's cleaner array type syntax (alternative to `T[]`)
- `[k:v]` map literals unchanged
- Existing list literal `[a, b, c]` in Mvel3Parser.g4 (line 42-43) needs to be repurposed

**Null safety (#620, #621):**
- Switch `!.` to `?.` (every modern language uses this)
- Add `?:` elvis operator
- `String?` nullable type with compile-time enforcement
- Flow typing after null checks
- Platform types for unannotated Java interop (Kotlin model)

**Primitives (#623):**
- Collection methods on primitive arrays without autoboxing
- `.filter()`, `.map()`, `.sum()` on `int[]` → transpiler routes to IntStream
- Method calls on primitive values → static utility calls

**Other issues filed:**
- #618 — Source-mapped error reporting (JSR-45 SMAP + ASM line rewriting)
- #619 — Whole-file .mvel compilation (needs Maven plugin for pre-transpilation)
- #624 — Lazy iterables `{T}` (low priority, deferred)
- #625 — Audit public compilation/execution APIs

### Queue after tuples
#622 → #623 → #620 → #621 → #625 → #619 → #618

### Key design principles (for implementation sessions)
1. **Pizza constraint:** Java syntax keeps Java semantics. Never redefine.
2. **[a, b, c] literal:** target type decides List vs array. `var` = List, `var[]` = array.
3. **[T] type:** MVEL alternative to `T[]`. Both mean array.
4. **(a, b, c):** tuples — heterogeneous, per-position types. Distinct from `[a, b, c]` which finds common type.
5. **No `List<int>`:** considered and rejected. Java interop makes it confusing. Use `int[]` or `[int]`.
6. **No `+` modifier:** `[String+]` for non-empty deferred — requires tracing emptiness through functions, too complex now.

### Ideas logged
- `IDEAS.md` — Mine Ceylon language features for MVEL3 sugar (Pizza approach)
