# HANDOFF — mvel

## Last Session

Working on #505 — Pluggable infix operators. Branch: `issue-505-pluggable-infix-operators`.

**What was done:**

1. **Deep research** — 9 languages surveyed (Kotlin, Scala, Groovy, Haskell, Swift, Rust, Raku, Ceylon, Drools DRL), Google Scholar papers on grammar extensibility, context-free parsing, and type-directed disambiguation. Full report: `docs/specs/issue-505-pluggable-infix-operators/research-prior-art.md`

2. **Comprehensive design spec** — 9 design decisions captured with rationale, alternatives, trade-offs. Covers grammar changes, annotation-based SPI (`@InfixOperator`, `@Left`, `@Right`, `@Arg`), four execution strategies (static, reusable instance, per-call, managed), imperfect reasoning `~` prefix, and Drools integration. Full spec: `docs/specs/issue-505-pluggable-infix-operators/2026-12-04-pluggable-infix-operators-design.md`

3. **Implementation plan** — 6 batches, 9 tasks. `docs/plans/2026-12-04-pluggable-infix-operators.md`

4. **Batch 1 complete — Parsing Foundation:**
   - Created `InfixOperatorExpr` AST node in javaparser-mvel fork (6 visitor files updated)
   - Added two grammar alternatives to `Mvel3Parser.g4`: `InfixOperatorExpression` and `ImperfectOperatorExpression`
   - Created `InfixOperatorExpressionConverter` and `ImperfectOperatorExpressionConverter`
   - Added visitor methods to `Mvel3ToJavaParserVisitor`
   - Added `visit(InfixOperatorExpr)` to `MVELPrintVisitor`
   - All 2280 tests pass (4 pre-existing failures unrelated to this work)

5. **Issues filed this session:** #507 (ANTLR4-generated AST nodes), #508 (richer expression grammar hierarchy), #509 (base visitor interface consistency for InfixOperatorExpr)

**Test counts:** 2280 total, 1 failure, 3 errors (all pre-existing), 266 skipped.

## What's Next

**Continue with Batch 2: Static Operator Pipeline** — the first end-to-end transpilation:
- Task 3: Create `@InfixOperator`, `@Left`, `@Right`, `@Arg` annotations + `OperatorRegistry` + `OperatorDescriptor`
- Task 4: Extend `CompilerParameters`, `TranspilerContext`, `MVELBuilder` + add `InfixOperatorExpr` case to `MVELToJavaRewriter` + end-to-end test

Then Batches 3-6: parameterized operators, instance strategies, imperfect reasoning, managed strategy.

## Things to Watch Out For

**javaparser-mvel fork must be built first.** The fork at `/Users/mdproctor/dev/javaparser-mvel` has the `InfixOperatorExpr` node. Run `mvn clean install -DskipTests` there before building MVEL3.

**Grammar change made parser more permissive.** `expression identifier expression` matches any bare identifier between two expressions. `x + 1 garbage here` now parses (infix with operator `garbage`). This is by design — semantic validation rejects unknown operators. The test `testTrailingInputAfterExpressionIsRejected` was updated. #508 tracks grammar hierarchy improvement.

**`InfixOperatorExpr.accept()` uses instanceof guard.** The `accept` method checks `instanceof DrlVoidVisitor` before dispatching because the base visitor interfaces don't have the visit method. This means `CloneVisitor`, `HashCodeVisitor`, etc. silently skip this node. #509 tracks the proper fix.

**Pre-existing test failures (not ours):** `testDeepProperty`, `testDeepProperty2` (type resolution null), `testMapAccess` (clone visitor null), `testMapAccessWithMethodCall` (type resolution null).

## Key Design Decisions

1. Context-free grammar — no `isPointFreeOperator()` during parsing
2. Open extensibility — any identifier can be infix when imported
3. Caller imports via `MVELBuilder.addOperator()`
4. `()` for operator arguments (not `[]`)
5. `~` prefix for imperfect reasoning — no grammar ambiguity (ANTLR4 base vs suffix alternatives)
6. Annotation-based SPI — `@Left`, `@Right`, `@Arg` for parameter mapping
7. Four execution strategies — static, reusable instance, per-call, managed
8. Imperfect symbolic operators — `~==`, `~>` etc. with optional args
9. New `InfixOperatorExpr` node — clean break from legacy `PointFreeExpr`

## Key Files

Grammar:
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — InfixOperatorExpression + ImperfectOperatorExpression alternatives

Converters:
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/InfixOperatorExpressionConverter.java`
- `src/main/java/org/mvel3/parser/antlr4/mveltojavaparser/expressions/ImperfectOperatorExpressionConverter.java`

Design:
- `docs/specs/issue-505-pluggable-infix-operators/2026-12-04-pluggable-infix-operators-design.md`
- `docs/specs/issue-505-pluggable-infix-operators/decisions.md`
- `docs/plans/2026-12-04-pluggable-infix-operators.md`

AST node (in javaparser-mvel fork):
- `/Users/mdproctor/dev/javaparser-mvel/javaparser-core/src/main/java/org/mvel3/parser/ast/expr/InfixOperatorExpr.java`
