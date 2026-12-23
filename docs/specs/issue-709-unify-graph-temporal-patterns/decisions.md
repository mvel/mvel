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
