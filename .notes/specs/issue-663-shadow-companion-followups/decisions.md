## D1: Null disambiguation model

**Choice:** Object[][] null-means-unset (no BitSet) unless D6 scalar storage is adopted
**Alternatives:**
- BitSet per dimension — necessary only when primitive `double[]` storage is used (D6), since primitives cannot hold null; deferred until D6 is implemented
- Two-state (set/unset only) — simpler but conflates "explicitly set to null" with "never set"
- Four-state enum (UNSET/NULL/UNKNOWN/UNKNOWABLE) — most expressive but adds complexity to every read/write path and raises state transition questions
**Rationale:** For all current imperfect types (CertaintyFactor, Probability, LogOdds, MassFunction, Belief — all Java records or final classes with no null sentinel), `null` in `Object[][]` already unambiguously encodes "unset." A BitSet is only needed once D6 adopts `double[]` primitive storage, since primitives cannot represent absence. D1's BitSet requirement is therefore a consequence of D6, not an independent choice. The shadow layer stays minimal and doesn't interpret what's stored. Per-type UNKNOWN sentinels (e.g., a CertaintyFactor.UNKNOWN for agenda-driven inference) are deferred as a per-type decision — required when rules need to distinguish "assessed but completely uncertain" from "never assessed."
**Trade-offs:** Types must define their own sentinels; no shadow-level query for "is this unknown" without knowing the type. When D6 lands, D1 must be extended to add BitSet for scalar dimensions.
**Sources:** Shadow.java (Object[][] only, no BitSet in current implementation), CertaintyFactor.java (record, no null sentinel), Probability.java, MassFunction.java, Belief.java, LogOdds.java
**Exploration:** revised (originally quick; R1-02 correctly identified BitSet-D6 dependency)
**Depends on:** (D6 adds BitSet when scalar storage is adopted)
**Status:** revised

## D2: Shadow write syntax mechanism

**Choice:** LHS rewrite in transpiler — treat `x.prop#dim = value` as assignment where the LHS is a shadow access; transpiler rewrites LHS to `shadow.set(dimIdx, propIdx, value)`
**Alternatives:**
- New grammar production — explicit shadow assignment rule in Mvel3Parser.g4. Redundant: the assignment rule is `expression bop = ('=' | '+=' | ...) expression` (both sides are `expression`), not a restricted `leftHandSide` non-terminal. HashTagExpression is a subtype of expression, so the parser already allows HashTagExpr on the LHS without any grammar change.
- Method syntax only — users call `shadow.set()` directly from Java. Simplest but least expressive; doesn't integrate with MVEL expression syntax.
**Rationale:** Mvel3Parser.g4 line 155-169 uses `expression bop = (...) expression` for all 12 assignment operators — not a restricted LHS rule. The grammar already parses `x.prop#dim = value`. The transpiler's `processAssignExpr` and interpreter's `handleAssignment` just need a new `HashTagExpression` instanceof branch mirroring the existing shadow read detection. No grammar change, no new AST nodes.
**Trade-offs:** None significant — this is the natural extension of the existing architecture.
**Sources:** Mvel3Parser.g4:155-169 (assignment grammar — expression on both sides), MVELToJavaRewriter.java:1678-1871 (processAssignExpr), Mvel3InterpreterVisitor.java:468-527 (handleAssignment)
**Exploration:** deep-analysis
**Status:** captured

## D3: Compound assignment scope

**Choice:** Fix interpreter compound assignment broadly — extend `handleCompoundAssignment` to support property access, indexed access, AND shadow targets
**Alternatives:**
- Match existing capability — transpiler supports compound via `rewriteAssign`, interpreter only supports simple assignment for shadow. Leaves a parity gap.
- Simple assignment only everywhere — defer compound even in the transpiler where it works for free via existing infrastructure.
**Rationale:** The interpreter limitation is broader than shadow — `obj.prop += x` doesn't work either. The fix has two orthogonal dimensions: target dispatch (add instanceof chain) and operator dispatch (wire `lookupBinaryConvention` before `ArithmeticOps` fallback). Both are well-understood changes that benefit all MVEL users, not just shadow. For shadow targets specifically, the compound assignment read path must call the same schema resolution logic as `tryShadowAccessInterpreted` — this 40-line method must be extracted into a reusable helper (e.g., `resolveShadowRead(ExpressionContext, String)`) so both the read path and the compound-write read-step can call it without duplication.
**Trade-offs:** Larger scope. The interpreter compound assignment fix touches code paths used by all expressions, not just shadow. The shadow read-path extraction is a prerequisite for correctness, not an optional cleanup.
**Sources:** Mvel3InterpreterVisitor.java:654-676 (handleCompoundAssignment — ArithmeticOps only, no shadow dispatch), Mvel3InterpreterVisitor.java:1059-1097 (tryShadowAccessInterpreted — schema resolution to extract), Mvel3InterpreterVisitor.java:324-342 (visitBinaryOperatorExpression — has convention resolution), lookupBinaryConvention (convention table matches OverloadRewriter)
**Exploration:** deep-analysis (revised to acknowledge shadow read-path extraction requirement)
**Depends on:** D2 (shadow write syntax — the HashTagExpr target branch)
**Status:** revised

## D4: Compound assignment semantics for imperfect types

**Choice:** Type-determined — shadow is transparent. The same compound operators that work on a local variable of type T work on `prop#dim`, and the same ones that fail, fail.
**Alternatives:**
- Custom accumulate operator (`prop#cf |= value` or `prop#cf ++= value`) calling a type-registered combine method — adds a new operator to the language grammar, risks collision with bitwise `|=`, requires a new convention table entry and grammar change. Benefit (consistency across imperfect types) does not outweigh the complexity cost.
**Rationale:** Compound assignment desugars to `target = target op value`. The `op` resolution uses convention methods (`add` for `+`, `subtract` for `-`, etc.). Most imperfect types don't define these (`CertaintyFactor` has no `add()`), so `name#cf += x` correctly fails at transpile time for the same reason `cf += x` fails for a local CertaintyFactor variable. Where types DO define the convention method (e.g., `MassFunction.add = combine`), compound assignment works. The shadow layer adds no special handling. If CertaintyFactor's author wants `+=` to work for CF accumulation, they add `add = combine` to CertaintyFactor — this is a one-line type change, not a language change. The inconsistency the reviewer observes is a type-author decision, not an architectural flaw. Note: `MassFunction.add = combine` aliases Dempster combination under additive syntax — Dempster combination is not commutative under high conflict, so `mf1 += mf2 ≠ mf2 += mf1` when focal elements conflict. This should be documented in MassFunction's Javadoc.
**Trade-offs:** Types must opt into convention methods by name; inconsistency across the imperfect type family is visible to users when only some types support `+=`. Commutativity semantics of `+=` on MassFunction require documentation.
**Sources:** CertaintyFactor.java (no add/subtract/multiply/divide), Probability.java (multiply only = and), Belief.java (no standard ops), MassFunction.java (add = combine, line 174-176), OverloadRewriter.conventionResolve (convention table)
**Exploration:** deep-analysis
**Status:** captured

## D5: Thread-safe registry approach

**Choice:** Custom `IdentityKey extends WeakReference<Object>` with explicit contracts — `hashCode()` caches `System.identityHashCode(referent)` at construction so it remains valid after the referent is GC'd; `equals()` short-circuits on `this == obj` first, then checks `get() != null && get() == other.get()` (live-key identity equality; two stale keys from different objects are not equal). Backed by `ConcurrentHashMap<IdentityKey, Shadow>` + `java.lang.ref.Cleaner` for automatic stale entry cleanup. `schemas` uses a `volatile` reference to an immutable `Map<Class<?>, ShadowSchema>` swapped atomically on each register() call (copy-on-write).
**Alternatives:**
- Manual `ReferenceQueue` polling on mutation — stale entries accumulate until the next attach/detach in read-heavy patterns. Rejected: `java.lang.ref.Cleaner` (JDK 9+, standard on Java 17+) runs cleanup callbacks automatically when GC collects the referent, eliminating the accumulation problem without any external dependency.
- Guava `MapMaker().weakKeys().concurrencyLevel(N).makeMap()` — identity semantics for weak keys by default. Rejected: adds a dependency for a single map.
- Striped `ReadWriteLock` on `IdentityHashMap` — simpler but contention under high read load in Drools multi-threaded evaluation.
- `ConcurrentHashMap<Class<?>, ShadowSchema>` for schemas — correct but heavier than needed. Schema registration is write-once at startup; read-many at evaluation time. `volatile` immutable map (copy-on-write) gives faster reads at the cost of slower writes — exactly the right tradeoff.
**Rationale:** MVEL3 targets Java 17+. `java.lang.ref.Cleaner` is JDK-standard (java.lang.ref), adds no dependency, and is the idiomatic Java 9+ approach for weak reference cleanup. The IdentityKey pattern is well-understood; `ConcurrentHashMap` provides lock-free reads for the shadows map. The schemas map has fundamentally different access patterns from the shadows map — write-once startup vs. read-many evaluation — so they warrant different synchronization strategies. **Threading model for Shadowed path:** `Shadowed` is a single-owner pattern — the POJO owns its shadow, single-threaded access is assumed. Shadow.java's `Object[][]` is intentionally unsynchronized; concurrent reads and writes on a single Shadow instance are the caller's responsibility. The calling framework (e.g., Drools) must serialize access to a Shadowed POJO's shadow within a session. **IdentityKey equals() contract:** A naive `get() == other.get()` implementation is incorrect: after GC, `get()` returns `null` for all stale keys, making them compare equal to each other under the naive contract. The correct contract is `this == obj` first (explicit identity shortcircuit), then `a != null && a == b` (live-key equality by object identity). In the specific Cleaner pattern where the callback captures the same IdentityKey instance used as the map key, `ConcurrentHashMap.remove(staleKey)` succeeds via JDK's internal `k == key` check before `key.equals(k)` — meaning the removal works even with a broken `equals()` by accident. The contract is specified explicitly so the design is self-sufficient and not reliant on this ConcurrentHashMap implementation detail.
**Trade-offs:** Custom IdentityKey wrapper adds ~30 lines of code. The Shadowed single-owner constraint must be documented as a contract requirement. IdentityKey.equals() must be implemented correctly as specified — a naive null-comparing implementation silently breaks any usage that does not rely on ConcurrentHashMap's identity shortcircuit.
**Sources:** ShadowRegistry.java (current HashMap + IdentityHashMap — both unsynchronized), ShadowSchema.java:21 (CACHE already ConcurrentHashMap), pom.xml (no Guava/Caffeine), java.lang.ref.Cleaner (JDK standard since Java 9)
**Exploration:** deep-analysis (revised: Cleaner over ReferenceQueue; volatile+immutable for schemas; Shadowed thread model explicit; IdentityKey equals() contract specified)
**Status:** revised

## D6: double[] optimization approach

**Choice:** Mixed storage in Shadow — `double[]` for scalar dimensions, `Object[]` for non-scalar — with transpiler co-design for scalar access in comparison contexts. Scope: transpiler-only. The interpreter continues using `Object[][]` unchanged.
**Alternatives:** None — the analysis showed that `double[]` storage alone moves allocation from set-time to get-time (worse for read-heavy workloads). The optimization only pays off with transpiler co-design to generate `getScalar()` calls that bypass wrapper construction.
**Rationale:** The benefit (memory footprint, cache efficiency, comparison-context performance) is entirely in the transpiled path. The interpreter's `tryShadowAccessInterpreted` calls `shadow.get()` and returns an Object — this path continues to use `Object[][]` with no mixed dispatch. Making the interpreter also use mixed storage would add complexity with no benefit (the interpreter doesn't generate bytecode comparisons; it evaluates at runtime through the same Object boxing). `getScalar(dimIdx, propIdx)` contract: throws `IllegalStateException` for unset cells (BitSet bit not set). Returning 0.0 would silently mislead comparisons (`x.prop#cf > 0.5` would be false for an unset CF, implying "assessed as very uncertain," not "never assessed"). NaN propagates through double arithmetic but `NaN > 0.5 == false` creates silent failures. Throwing is the safest contract — it forces explicit "is-set" checks before scalar comparisons, which is the right behavior for rule evaluation correctness.
**Trade-offs:** Transpiler-only scope means the interpreter gets no performance benefit from D6. The BitSet from D1 (once D6 lands) must be checked on every `getScalar()` call. `get()` on scalar dimensions reconstructs wrapper (allocation on read), so non-optimized code paths are slightly worse than pure Object[][] — acknowledged and accepted.
**Sources:** Shadow.java (Object[][] values), OverloadRewriter.java:296-304 (toCrisp fallback), CertaintyFactor/Probability/LogOdds (single-double records), Mvel3InterpreterVisitor.java:1059-1097 (tryShadowAccessInterpreted — stays on Object path)
**Exploration:** deep-analysis (revised: transpiler-only scope explicit; getScalar() contract defined)
**Depends on:** D1 (BitSet for unset-cell tracking in scalar dimensions)
**Status:** revised

## D-A: ShadowSchema CACHE scope — global per class, compile-time vs runtime schema resolution

**Choice:** ShadowSchema.CACHE is a global static ConcurrentHashMap — one schema per class, shared across all sessions. Schema resolution differs by execution path: the interpreter resolves schemas at evaluation time (per-session override via ShadowRegistry works), while the transpiler resolves schemas at compile time and bakes dimension/property indices as integer literals into generated Java code (per-session override has no effect on already-compiled expressions).
**Alternatives:**
- Per-session CACHE — avoids global state but adds overhead for cache lookup and invalidation on every fromClass() call; requires a session context be threaded through schema resolution.
- No CACHE, only ShadowRegistry — eliminates global state entirely but requires explicit register() calls for every @Imperfect class; breaks the zero-configuration fromClass() ergonomics.
- Runtime index resolution in transpiled code — transpiler emits `schema.dimensionIndex("cf")` calls instead of integer literals, preserving runtime flexibility. Rejected: adds a string lookup and method call on every shadow access in the hot evaluation path, negating the performance benefit of transpilation.
**Rationale:** The global CACHE is correct for the common case: an @Imperfect class has one natural schema defined by its annotation. Both the interpreter (tryShadowAccessInterpreted:1072-1083) and transpiler (tryShadowAccess:1025-1029) check the registry before the CACHE, so registry-registered schemas take priority during resolution. However, the transpiler freezes the resolved indices as `IntegerLiteralExpr` literals (lines 1054-1055, 1061-1062) — once compiled, the generated code uses hardcoded integers regardless of what schema is registered at runtime. In the Drools context, rules are compiled once at KieBase creation and shared across KieSessions. The compile-time registry determines indices for all sessions that use that KieBase. A session that registers a different schema via its ShadowRegistry will NOT change the indices in already-compiled rule evaluators.
**Trade-offs:** Two sessions using `ShadowSchema.fromClass()` directly for the same class will get the same schema (first-write-wins in computeIfAbsent). Per-session schema differences require explicit ShadowRegistry registration and injection into EvalContext. For interpreted expressions, per-session override works (schema resolved at evaluation time). For transpiled expressions, schema indices are baked at compile time — the compile-time registry determines indices for all runtime sessions. Registering a schema with different dimension ordering at runtime against already-compiled transpiled expressions would silently read the wrong dimension.
**Sources:** ShadowSchema.java:21 (CACHE static ConcurrentHashMap), ShadowSchema.java:71-78 (fromClass — CACHE.computeIfAbsent), Mvel3InterpreterVisitor.java:1072-1083 (registry.schemaFor() checked before fromClass()), MVELToJavaRewriter.java:1025-1029 (transpiler registry check), MVELToJavaRewriter.java:1054-1062 (IntegerLiteralExpr baking of dimIdx/propIdx)
**Exploration:** revised (R2-01: compile-time vs runtime schema resolution distinction made explicit)
**Status:** revised

## D-B: Shadow writes are dynamically typed — no validation at write site

**Choice:** `shadow.set(dimIdx, propIdx, value)` accepts any Object without type validation. ClassCastException is deferred to the read site (the get() call that casts to the expected dimension type).
**Alternatives:**
- Type validation at write site — `shadow.set()` checks `value instanceof schema.dimensionType(dimIdx)` and throws immediately. Requires schema to be passed to set(), adding overhead.
- Static type-checking at transpile time — transpiler verifies the RHS type against the declared dimension type. Requires MVEL to have static type inference for the RHS expression.
**Rationale:** MVEL is a dynamically-typed language. Static type-checking at transpile time conflicts with MVEL's core design. Write-site validation would add instanceof overhead to every set() call, which is on the hot path in rule evaluation. The deferred-failure (ClassCastException at read time) is consistent with MVEL's overall dynamic typing and with Java's own erasure-based collections before generics enforcement. This is a stated trade-off, not an accidental gap.
**Trade-offs:** Type errors surface late (at read site, not write site). Users who write `x.prop#cf = "wrong_type"` get a ClassCastException at the point where the value is consumed, which may be distant from the write. Explicit type assertions at the set() call site are the caller's responsibility if fail-fast validation is needed.
**Sources:** Shadow.java:16-18 (set() — no validation), Mvel3InterpreterVisitor.java:1059-1097 (tryShadowAccessInterpreted — casts on get())
**Exploration:** captured (implicit decision surfaced by R1-10)
**Status:** captured
