# HANDOFF — mvel

## Last Session (2026-12-25 — pathN type-safe entry)

Completed #724 (pathN type-safe entry pattern for OOPath). Designed, implemented, tested, and reviewed.

### What was built

- **TypedPath Permuplate template** (`mvel3-core/src/main/permuplate/org/mvel3/oopath/TypedPath.java`) — generates `TypedPath2` through `TypedPath8`. Each class carries all N declared type parameters, has self-returning `path()` / `pathArray()` / `pathSingle()` / `filter()` with erased intermediates, and a typed `fn(FunctionN<A,...,R>)` terminal that bridges to `OOPathQuery` via `TupleN.map()`.
- **pathN() entry methods** on `PathBuilder1` — 7 methods (`path2()` through `path8()`), suppressed from `PathBuilder2`–`PathBuilder8` via `@PermuteOmit(when = "true")`.
- **TypedPathTest** — 9 tests covering fn() with individual args, select(), filter, pathArray, pathSingle, parity with step-by-step builder, cross-step typed access, and where() post-filter.

### Key decisions

- **Self-returning countdown, not 2D matrix** — TypedPathN returns `this` from every `path()` call. Erased intermediates (raw Function1). 7 generated classes vs ~46 for a fully typed alternative. Justified because pathN() is for the MVEL transpiler, not human use.
- **FunctionN with individual args** — `fn()` takes `Function3<Dept, Team, Doctor, R>` not `Function2<Doctor, Tuple3, R>`. Consistent with permuplate functional families (NCtxConsumer/NCtxPredicate pattern).
- **TupleN.map() as the bridge** — `fn()` body: `(R) ((TupleN) tuple).map(mapper)`. The `(R)` cast is necessary because raw TupleN erasure makes `map()` return Object.
- **fn1() test helper** — raw `Function1` casts don't work with method references or typed lambdas. `fn1(Hospital::departments)` wraps typed `Function1<A,B>` to raw for passing to erased `path()`.

### What didn't work

- Raw `Function1` cast on method references: `(Function1) Hospital::departments` doesn't compile. Java can't match the method reference to raw Function1's `apply(Object)`. Solved with the `fn1()` helper.
- Initial `fn()` body without `(R)` cast: `((TupleN) tuple).map(mapper)` returns Object from raw tuple. Compile error on all 7 generated classes.

## References

- Spec: `docs/specs/issue-724-pathbuilder-type-safe-entry/2026-12-25-pathN-type-safe-entry-design.md`
- Plan: `.notes/plans/2026-12-25-pathN-type-safe-entry.md`
- Decisions: `.notes/specs/issue-724-pathbuilder-type-safe-entry/decisions.md`
- Diary: `docs/blog/2026-12-25-mdp10-the-generics-wall.md`
- Template: `mvel3-core/src/main/permuplate/org/mvel3/oopath/TypedPath.java`
- Tests: `mvel3-core/src/test/java/org/mvel3/oopath/TypedPathTest.java`
- Drools reference: `~/dev/permuplate/permuplate-mvn-examples/.../drools/RuleOOPathBuilder.java`
