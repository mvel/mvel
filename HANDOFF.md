# HANDOFF — mvel

## Last Session

Completed #611 (imperfect reasoning operators). 3322 tests green, 0 regressions.

### What Was Built

**#611 — Convention-based operator overloading + Probability and CertaintyFactor**

- Refactored `OverloadRewriter` from 5 hard-coded per-type handlers to 1 (BigDecimal retained) + convention-based resolver
- `conventionResolve()` discovers operator methods from type signatures at transpile time via JavaParser's `ResolvedReferenceType.getAllMethods()`
- Convention table maps operators to candidate method names: `+` → `[add, shift]`, `-` → `[subtract, unshift, distance]`, `*` → `[multiply, multiplyBy]`, `&&` → `[and]`, etc.
- `java.lang.*` guard prevents convention resolver from matching String.compareTo, Integer.compareTo etc.
- `matchesType()` handles generic type parameters by stripping to raw name comparison
- Cross-currency compile-time check intentionally dropped — runtime check in `Quantity.add()` covers all cases
- `Probability` record: `and`/`or`/`not`/`multiply`/`toCrisp`/`compareTo`, factory methods for `#` syntax
- `CertaintyFactor` record: `and`/`or`/`not`/`combine` (MYCIN three-branch formula), `toCrisp`/`compareTo`
- `CertaintyFactorCombine` InfixOperator for `cf1 combine cf2` syntax
- `FuzzyValue` gained `toCrisp()` (marginalization contract)
- `Point` and `UncertainQuantity` implement `Comparable` (siValue comparison)
- `Quantity` gained cross-type `UncertainQuantity` methods (add, subtract, multiplyBy, divideBy)
- Interpreter: convention-based MethodHandle caching replaces hard-coded `instanceof FuzzyValue` checks
- Three-way cache key `(leftClass, methodName, rightClass)` for binary operators, sentinel for negative cache
- `ArithmeticOps.intCompare()` gained `toCrisp()` fallback for imperfect-type vs numeric comparisons
- Convention-based `!` in both transpiler (`MVELToJavaRewriter`) and interpreter

### Issues Filed (5 — layer 2 gate)

- #655 — Dempster-Shafer BeliefMass value type
- #656 — Conditional Bayesian updating — bayes() operator
- #657 — Multi-valued epistemic types — EpistemicState
- #658 — Shadow companion architecture — @Imperfect annotation
- #659 — ± prefix operators for shadowed property comparisons

### Key Files Changed

- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java` — convention resolver (+160, -222)
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — convention `!`
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — MethodHandle caching
- `mvel3-core/src/main/java/org/mvel3/interpreter/ArithmeticOps.java` — toCrisp fallback
- `mvel3-core/src/main/java/org/mvel3/imperfect/Probability.java` — new
- `mvel3-core/src/main/java/org/mvel3/imperfect/CertaintyFactor.java` — new
- `mvel3-core/src/main/java/org/mvel3/imperfect/CertaintyFactorCombine.java` — new

### What's Next

Next queue item: #653 (fuzzy value serialization for human + LLM).
