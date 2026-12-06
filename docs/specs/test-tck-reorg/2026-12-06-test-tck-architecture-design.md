# MVEL3 Test TCK Architecture

**Date:** 2026-12-06
**Status:** Approved
**Scope:** Reorganize all MVEL3 tests into a TCK-style architecture

## Problem

The current test suite (141 files, ~800+ test methods) is organized by historical provenance and execution mechanism rather than by what it tests:

- `Mvel3InterpreterTest` is the only class running both COMPILED and INTERPRETED modes — but it's misnamed (it's not testing interpreter internals)
- `MVELCompilerTest` tests expression behaviour, not compilation — it just uses the compiled path
- Two copies of the same MVEL2 tests exist: `compat/mvel2` (through a 220-line API shim) and `compat/mvel3` (hand-adapted to MVEL3 syntax)
- Only ~130 of ~800+ behaviour tests run both execution modes
- Mixed JUnit 3/4 and JUnit 5 styles
- `ExecutionMode` is trapped inside a single test class

## Design Principles

1. Tests organized by **specification area** (what they verify), not provenance
2. All behaviour tests run **both COMPILED and INTERPRETED** via parameterization
3. **No tests deleted** — duplicates kept until 100% overlap confirmed in a later pass
4. Tests that verify pipeline stage internals (transpiler source output, parser AST, interpreter classes) stay single-mode
5. MVEL2 features in limbo (`empty`, `isdef`) kept as `@Disabled` living documentation

## Two Test Patterns

The entire test suite uses only two assertion patterns:

1. **Source assertion** — MVEL expression → generated Java source → assert the source string. Tests the transpilation stage. Single-mode.
2. **Behaviour assertion** — MVEL expression → evaluate → assert the result. Tests expression semantics. Dual-mode.

Everything currently labelled "compiler test" or "interpreter test" is actually pattern 2.

## Infrastructure

### ExecutionMode enum

Extracted from `Mvel3InterpreterTest` to `org.mvel3.test.ExecutionMode`. Two values: `COMPILED`, `INTERPRETED`. Each knows how to execute an expression via its respective API path.

### DualModeTest interface

Provides the `@ParameterizedTest @EnumSource(ExecutionMode.class)` pattern and common assertion helpers (`assertEval`, `assertEvalEquals`, etc.). Any test class that implements this gets dual-mode parameterization.

## Package Structure

```
org.mvel3.test/
  ExecutionMode.java              — extracted enum
  DualModeTest.java               — interface with assertion helpers

org.mvel3.tck/                    — language behaviour (all dual-mode)
  ArithmeticTest                  — numeric types, coercion, precedence, BigDecimal
  StringTest                      — concatenation, interpolation, operations
  CollectionTest                  — lists, maps, sets, access, iteration, inline literals
  ControlFlowTest                 — if/else, ternary, for, while, do-while, switch
  OperatorTest                    — comparison, logical, bitwise, instanceof, custom infix
  PropertyAccessTest              — dot, nested, null-safe (!.), indexed, chained
  MethodInvocationTest            — instance, static, overloaded, varargs, chained
  TypeCoercionTest                — implicit promotion, widening, BigDecimal handling
  AssignmentTest                  — simple, compound, increment/decrement
  LambdaTest                      — inline lambdas, closures
  FunctionTest                    — declared functions, recursion
  ImportTest                      — static imports, wildcards
  MutationBlockTest               — with/modify/compact syntax
  CastAndConversionTest           — explicit casts, type conversions
  CrossPathConsistencyTest        — asserts COMPILED and INTERPRETED agree (kept as cross-check)

org.mvel3.tck.compat/             — MVEL2 features in limbo (not yet ported)
  EmptyOperatorTest               — @Disabled, documents empty operator gap
  IsDefOperatorTest               — @Disabled, documents isdef gap
  (other unported MVEL2 features) — living documentation of feature delta

org.mvel3.api/                    — API surface tests (dual-mode where applicable)
  MapContextTest                  — MVEL.map() builder, map context evaluation
  ListContextTest                 — MVEL.list() builder
  PojoContextTest                 — MVEL.pojo() builder
  BatchCompilationTest            — batch compile API
  PersistenceTest                 — lambda persistence/restore (COMPILED-only)
  ClassFilterTest                 — security/sandboxing
  ExceptionHierarchyTest          — exception types and messages

org.mvel3.transpiler/             — source assertion tests (stays, single-mode)
  MVELTranspilerTest              — expression → Java source verification
  ConstraintTranspilerTest        — constraint-specific transpilation
  CompilationUnitTranspilerTest   — full-class transpilation

org.mvel3.parser/                 — AST assertion tests (stays, single-mode)
  Antlr4MvelParserTest
  Antlr4MvelParserJavaParserASTTest
  MvelValidationTest

org.mvel3.internal/               — class unit tests (stays, mode-specific)
  EvalContextTest                 — interpreter internals
  PropertyResolverTest            — interpreter internals
  TypeResolverTest                — type resolution
  OperatorRegistryTest            — operator registry
  ReadPropertiesTest              — variable analysis

org.mvel3.lambda/                 — lambda extraction tests (COMPILED-only)
  (existing lambda/persistence test classes)

org.mvel3.generators/             — code generator tests (separate module, unchanged)
```

## Absorption Rules

1. Every compat test (mvel2 and mvel3 adapted) is categorized into its TCK area by what it tests
2. Expressions rewritten to valid MVEL3 syntax: double quotes, explicit `return`, standard `for(:)` loops, `var` declarations, etc.
3. No test deleted — if a compat test covers a case the TCK doesn't have, it goes in; duplicates stay until later dedup pass
4. `@KnownCompatibility` annotations removed — syntax has been ported, annotation is no longer meaningful
5. `isdef`/`empty` tests stay `@Disabled` in `tck.compat/` as feature-gap documentation
6. `Mvel3TestSupport` shim and `AbstractTest` removed after all mvel2 compat tests are absorbed

## MVEL2 Features — Status

| Feature | Status | Action |
|---|---|---|
| `with`/`modify`/compact mutation | Already implemented (grammar → interpreter) | Fill compiled-mode test gaps |
| `!.` null-safe navigation | Already implemented | Fill compiled-mode null-case test gaps |
| Custom infix operators | Already ported | Tests absorbed as-is |
| `empty` operator | Not implemented | Keep as `@Disabled` in `tck.compat/` |
| `isdef` operator | Not implemented (variables resolved statically) | Keep as `@Disabled` in `tck.compat/` |
| `foreach` | Not porting — superseded by `for(:)` and lambdas | Rewrite tests |
| Projections | Not porting — superseded by lambdas/streams | Rewrite tests |
| Single-quote strings | Not porting — MVEL3 follows Java char semantics | Rewrite to double quotes |
| Block-syntax implicit return | Not porting — MVEL3 requires explicit `return` | Rewrite tests |
| `this` as root context | Not porting — MVEL3 `this` refers to Evaluator | Rewrite tests |
| `soundslike`/`strsim`/`convertable_to`/`is` | Not porting — niche | Rewrite or `@Disabled` |

## Test Style

- JUnit 5 + AssertJ everywhere — no JUnit 3/4
- All behaviour tests implement `DualModeTest`
- `assumeTrue(mode != X, "reason")` for features that genuinely only work in one mode, with a documented reason
- Tests within each TCK class ordered by complexity (simple cases first, edge cases last)

## Constraints

- **No tests lost or deleted** — this is a reorganization, not a cull
- **Build must pass after every batch** — incremental migration, not big-bang
- **Existing test domain objects** (`Foo`, `Order`, `Base`, etc.) consolidated — compat/mvel2 has its own copies in `res/`; these merge or are replaced by the existing MVEL3 domain objects

## Execution Order

1. Infrastructure first (extract `ExecutionMode`, create `DualModeTest`)
2. Migrate existing non-compat tests into TCK structure
3. Absorb compat/mvel3 adapted tests (already JUnit 5, easier)
4. Absorb compat/mvel2 tests (requires syntax rewrite + JUnit modernization)
5. Fill compiled-mode test gaps (`with`, `!.`)
6. Remove `Mvel3TestSupport` shim and `AbstractTest` once empty
