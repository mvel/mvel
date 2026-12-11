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

## D4: Supported collection methods — full set

**Choice:** Support the full set of primitive stream methods: filter, map, sum, forEach, min, max, average, count, sorted, reduce, anyMatch, allMatch, noneMatch, distinct
**Alternatives:**
- Only the four from the issue (filter, map, sum, forEach) — tighter scope but incomplete
**Rationale:** All methods have direct stream equivalents with no ambiguity. Users expect the full stream vocabulary once collection methods exist.
**Trade-offs:** More test cases; distinct requires boxing internally (IntStream has no native distinct)
**Sources:** Java IntStream/LongStream/DoubleStream API, issue #623
**Exploration:** quick
**Status:** captured

## D5: Chaining — single stream pipeline

**Choice:** Detect chains and emit one continuous stream pipeline (scores.filter(...).map(...) → Arrays.stream(scores).filter(...).map(...).toArray())
**Alternatives:**
- Materialise at each step — each call wraps in Arrays.stream() and .toArray() independently. Generates unnecessary intermediate arrays and is slower.
**Rationale:** The AST represents chains as nested MemberReferenceExpression nodes. We detect when the scope is itself a rewritten stream call and skip materialise/re-stream. This matches Kotlin/Scala behaviour and user expectations.
**Trade-offs:** More complex rewriting logic — must track when we're inside a chain vs. a terminal position
**Sources:** MVELToJavaRewriter.java MethodCallExpr handling, JavaParser AST structure
**Exploration:** quick
**Status:** captured

## D6: Primitive value static dispatch — solver-driven, not whitelisted

**Choice:** For method calls on primitives, use the symbol solver to check if the wrapper class has a static method with the same name accepting the primitive as first arg. If yes, static dispatch. If no, fall back to boxing.
**Alternatives:**
- Whitelist specific methods (toString, compareTo, hashCode) — manually maintains what the solver already knows
- Always box — current behaviour, adds autoboxing overhead
**Rationale:** The symbol solver already resolves methods on wrapper classes at transpile time. No runtime reflection needed. A whitelist would be a manual, incomplete copy of what the solver provides.
**Trade-offs:** Slightly more complex lookup in the MethodCallExpr handler; must handle edge cases where the static method signature doesn't match (e.g., static method exists but with different parameter types)
**Sources:** MVELToJavaRewriter.java:743, JavaParser ReflectionTypeSolver, java.lang.Integer/Long/Double static methods
**Exploration:** quick
**Status:** captured
