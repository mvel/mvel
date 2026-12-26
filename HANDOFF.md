# HANDOFF — mvel

## Last Session (2026-12-26 — wrap)

Four issues completed on stacked branch `issue-672-tck-epistemic-state-tests`. 11 done items waiting to land (7 from prior sessions + 4 from this one).

### What was done

| # | Title | What changed |
|---|-------|-------------|
| 672 | TCK: EpistemicState transpiler tests | 9 transpiler tests (factory calls, ~combine/~discount rewriting, toCrisp numeric comparison) + 2 cross-type safety TCK tests with MVELCompilationException assertions |
| 699 | Zero-copy MvelIterable bridging | `shouldBridgeToMvelIterable()` + `MVEL_ITERABLE_METHODS` set in MVELToJavaRewriter. When filter/map/etc. called on external Iterable, transpiler wraps receiver with `MvelIterable.from()`. O(1), lazy, no copies. 6 E2E tests in IterableTest + 2 transpiler tests in MVELTranspilerTest |
| 698 | MethodHandle property resolver | `ReflectivePropertyResolver.MethodAccessor` now uses `MethodHandle` via `publicLookup().unreflect()`. FieldAccessor also converted via `unreflectGetter()`. Old accessors retained as fallback for IllegalAccessException |
| 494 | Method/class resolution caching | Static `ConcurrentHashMap` in MethodInvoker caches `(Class, name, argTypes) → Method`. Per-context `HashMap` in EvalContext caches `resolveClass()` results |

### Code review findings addressed

- MethodHandleAccessor: re-throws `Error` subclasses before wrapping in RuntimeException
- Cross-type safety tests: added `.isInstanceOf(MVELCompilationException.class)` assertions

### For next session

`work continue` — #704 (schema-ref-resolution, S/Med) is active. No work done on it yet.

11 done items waiting to land — run `work end` when ready to close the branch.

### Queue (in .plan)

| # | Title | Scale | Complexity | Status |
|---|-------|-------|------------|--------|
| 704 | schema-ref-resolution | S | Med | Active, not started |

### Key context for #704

Schema reference resolution — no prior work. Fresh start needed. Topic change from transpiler/interpreter performance work done this session.

## References

- Diary: `docs/blog/2026-12-26-mdp13-when-lists-learn-to-filter.md`
