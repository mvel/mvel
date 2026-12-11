## D1: Scope — both features in one issue

**Choice:** Implement both collection methods on primitive arrays AND static dispatch for methods on primitive values in a single issue
**Alternatives:**
- Split into two issues — lower per-issue complexity but touches the same code twice
**Rationale:** Both features share the same type-resolution infrastructure in MVELToJavaRewriter's MethodCallExpr handling (line 743). Splitting would mean two passes over the same code path.
**Trade-offs:** Larger single PR; more test surface in one go
**Sources:** MVELToJavaRewriter.java:743 (autoWrapPrimitiveWithMethod), issue #623
**Exploration:** quick
**Status:** captured

## D2: Widening scope — all primitive array types

**Choice:** Support all eight primitive array types, not just int[]/long[]/double[]
**Alternatives:**
- Only int[]/long[]/double[] (direct Arrays.stream() support) — simpler but incomplete
**Rationale:** The widening is mechanical (byte/short/char → IntStream, float → DoubleStream). Doing it now avoids a follow-up issue for the remaining types.
**Trade-offs:** More generated code patterns to test; widened types have different return semantics (see D3)
**Sources:** Java stream API (IntStream, LongStream, DoubleStream), issue #623
**Exploration:** quick
**Status:** captured

## D3: Return types for widened primitive arrays

**Choice:** Return the stream's natural type (e.g., short[].filter() returns int[], float[].map() returns double[])
**Alternatives:**
- Narrow back to original type — preserves user's type but costs a copy and risks data loss
**Rationale:** MVEL's philosophy is "the transpiler picks the cheapest path." Widening is safe; narrowing risks data loss if the lambda widens values. short[]/byte[]/char[] are rare in practice.
**Trade-offs:** Type changes silently from the user's perspective (short[] → int[])
**Sources:** MVELToJavaRewriter.java, Java stream API behaviour
**Exploration:** quick
**Status:** captured
