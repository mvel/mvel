## D1: Correlation mechanism — MatchContext threading

**Choice:** MatchContext threading — introduce a MatchContext that accumulates named bindings as the NFA advances. Guards become context-aware (BiPredicate<Object, MatchContext> or richer). Each transition can optionally bind the matched value to a name. MatchContext travels with each partial match.
**Alternatives:**
- Binding as separate NFA actions — keep guards as Predicate<Object>, add action callbacks on transitions for writes, separate check transitions for reads. More complex NFA for same result.
- Stateful guard closures — guards capture shared mutable map via closures. Simple NFA but coupling hidden in closures, temporal layering awkward.
**Rationale:** Most explicit about what flows through the NFA. MatchContext is the natural place for temporal metadata to attach later (timestamps, windows). Guards seeing context is cleaner than hidden mutable state.
**Trade-offs:** Guards change from Predicate<Object> to a context-aware form — this is a breaking change to the existing PatternStep API. Existing Predicate<Object> guards need an adapter.
**Sources:** PatternStep.java, NFAState.java, GraphPatternEngine.java, issue #709
**Exploration:** quick
**Status:** captured

## D3: Guard API — PatternGuard replaces Predicate

**Choice:** Replace `Predicate<Object>` with `@FunctionalInterface PatternGuard { boolean test(Object input, MatchContext ctx); }` across all PatternStep variants. Existing no-context predicates get `PatternGuard.of(Predicate<Object>)` adapter. `where()` gains a `where(PatternGuard)` overload.
**Alternatives:**
- Keep Predicate, add optional PatternGuard — two guard fields per step, ordering confusion, complexity for backwards compat that doesn't matter at alpha.
- MatchContext as ThreadLocal — zero API change but hidden coupling, breaks parallel execution, testing nightmare.
**Rationale:** Alpha API, clean break is worth it. One guard type, one concept. Every guard can access context uniformly. PatternGuard.of() adapts existing Predicate usage trivially.
**Trade-offs:** Breaking change to all PatternStep records and existing test code. Acceptable at alpha.
**Depends on:** D1 (MatchContext threading)
**Sources:** PatternStep.java (sealed interface, all record variants), NFAState.Transition
**Exploration:** quick
**Status:** captured

## D2: Negation construct — NegationStep as new PatternStep variant

**Choice:** NegationStep as a dedicated PatternStep variant — `NegationStep(List<PatternStep> negated, Quantifier, Predicate)`. Thompson's construction builds it as a zero-width assert-not: if the negated sub-pattern matches, the NFA blocks (dead state); if no match, advance via epsilon.
**Alternatives:**
- Negation as modifier on transitions — `negated` flag on `NFAState.Transition`, executor prunes matching paths. Simpler construction but semantics spread between construction and execution.
- Negation as GroupStep with negation flag — reuse GroupStep with boolean `negated`. Overloads GroupStep's meaning, confusing.
**Rationale:** Negation is a genuinely distinct semantic concept (assert-not). A dedicated step type makes the algebra explicit and composable. The NFA extension for zero-width assertions is bounded complexity.
**Trade-offs:** Zero-width assertions complicate Thompson's construction beyond the standard model. The NFA executor needs assertion-aware logic.
**Depends on:** D1 (MatchContext — negation guards may reference bindings from earlier matches)
**Sources:** PatternStep.java, PatternNFA.java, issue #709
**Exploration:** quick
**Status:** captured

## D4: Binding declaration — .as() on PatternStep

**Choice:** Add `String bindingName()` to PatternStep interface (nullable). Add `.as(String name)` fluent method. Usage: `PatternStep.type(Employee.class).as("emp").where(guard)`. NFA executor reads binding name from step and writes to MatchContext after successful transition.
**Alternatives:**
- BindingStep decorator — `PatternStep.bind("emp", innerStep)`. More compositional but verbose, adds nesting depth.
**Rationale:** Binding is a property of "this step matched" — keeping it on the step is natural. `.as("emp")` reads well. Avoids wrapper nesting.
**Trade-offs:** Adds a nullable field to every PatternStep record. Minor — most steps leave it null.
**Depends on:** D1 (MatchContext), D3 (PatternGuard)
**Sources:** PatternStep.java
**Exploration:** quick
**Status:** captured

## D5: MatchContext mutability — immutable copy-on-write

**Choice:** MatchContext is immutable. Binding a value creates a new MatchContext with the added entry. Each NFA path carries its own instance. `MatchContext.EMPTY` is the starting value.
**Alternatives:**
- Mutable with fork-on-split — mutable context, forked when NFA splits at epsilon transitions. Fewer allocations for linear paths but fork semantics are tricky, merge is complex.
**Rationale:** Immutable is simpler, safer, thread-safe by construction. No rollback needed. Paths can't corrupt each other. Allocation cost is negligible for pattern matching. Temporal layering gets concurrent stream safety for free.
**Trade-offs:** Object allocation per binding per path. Negligible for graph pattern sizes.
**Depends on:** D1 (MatchContext threading)
**Sources:** GraphPatternEngine.java (MatchIterator, advance())
**Exploration:** quick
**Status:** captured
