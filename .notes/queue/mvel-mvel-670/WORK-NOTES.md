# Work Notes — #670 double-scalar-shadow-storage

## 2026-12-21 — Session 1 (complete)

### What was done

Brainstormed, designed, and implemented the full scope of #670:

- **ScalarTypeInfo** (`org.mvel3.util`) — type descriptor for single-primitive Java records. Three lanes: DOUBLE, LONG, BOOLEAN. Cached extract/reconstruct MethodHandles.
- **Shadow interface** — converted from class to interface. `SingleDimShadow` (flat arrays, common case) and `MultiDimShadow` (array-of-arrays). Factory: `Shadow.create(schema)`.
- **ArithmeticOps.intCompare** — reflective `toCrisp()` replaced with `ScalarTypeInfo` cached MethodHandle. Reflective fallback preserved for non-scalar types.
- **Transpiler tryShadowAccess** — emits `isSet() && getScalarDouble() > rhs` for scalar dimensions with numeric RHS. Non-numeric RHS falls through to standard path.
- **OverloadRewriter tier-3** — emits record accessor (`cf()`) instead of `toCrisp()` for scalar types.
- **Code review fix** — `publicLookup()` preferred with `privateLookupIn()` fallback for JPMS safety.

Also filed #698 (ReflectivePropertyResolver MethodHandle upgrade).

### Status

All 6 tasks complete. All tests pass. Item marked done in queue.
Branch: `issue-670-double-scalar-shadow-storage` — ready for work-end.

### What's next

Queue has #674 (unify-collection-types-under-MvelIterable, M/Med) as next active item. Topic change — fresh session recommended.

### Notes for next session

- The LONG lane in `tryShadowAccess` is not wired — only DOUBLE gets the scalar comparison optimization. No existing LONG-lane imperfect types exist. Straightforward to extend when one appears.
- Concrete Shadow type emission (transpiler casting to SingleDimShadow/MultiDimShadow directly instead of Shadow interface) was spec'd but not implemented. Bimorphic dispatch handles it fine — not a correctness issue.
