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
