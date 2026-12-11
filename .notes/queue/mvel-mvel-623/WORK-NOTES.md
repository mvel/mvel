# Work Notes — mvel/mvel#623: Collection methods on primitives

## Session 2026-12-11

### What was done

Designed and implemented both features from the issue:

1. **Collection methods on primitive arrays** — new `PrimitiveArrayMethodRewriter` class handles `.filter()`, `.map()`, `.sum()`, `.forEach()`, `.min()`, `.max()`, `.average()`, `.count()`, `.sorted()`, `.distinct()`, `.reduce()`, `.anyMatch()`, `.allMatch()`, `.noneMatch()` on all primitive array types.
   - `int[]`/`long[]`/`double[]` use direct `Arrays.stream()` 
   - `byte[]`/`short[]`/`char[]` widen to `IntStream` via range+map
   - `float[]` widens to `DoubleStream` via range+mapToDouble
   - `boolean[]` explicitly excluded

2. **Primitive value static dispatch** — `x.toString()` → `Integer.toString(x)` instead of boxing. Solver-driven: enumerates wrapper class static methods, falls back to boxing when no match. Only special case: `compareTo` → `compare`.

3. **Chain detection** — `a.filter(...).map(...)` emits a single stream pipeline. Bottom-up rewrite detects previously-rewritten stream expressions and unwraps the terminal before chaining. Root verification prevents false positives on user code using Java's native Stream API.

4. **Review fixes** — false positive guard on `isStreamExpression`, explicit `boolean[]` guard, added `char[]` test and unrecognized method fallthrough test.

### Key files changed

- `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java` — new (all stream lowering logic)
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — three-way branch at MethodCallExpr handler + `tryPrimitiveStaticDispatch` + `MethodAmbiguityException` catch
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` — 36 new tests (transpiler + E2E)

### State

Item is **done**. 242 transpiler tests pass, 0 regressions. 8 commits on branch.

### What is next in queue

mvel/mvel#630 — Interpreter stepped range in brackets

### Notes for next session

- The `MethodAmbiguityException` catch at MVELToJavaRewriter line ~837 (VDE handler) was added because JavaParser's solver can't resolve our generated `Arrays.stream(a)` expressions — the cloned `a` node loses type context. This is a workaround, not a fix.
- Pre-existing: 30 `LambdaTest` failures in compiled mode (ExecutionMode[1]) — not caused by this work.
