# Triage Remaining Skipped Tests — Design Spec

**Issue:** mvel/mvel#581
**Branch:** issue-581-triage-skipped-tests
**Date:** 2026-12-07

## Summary

Address the 36 remaining `@Disabled` tests outside DrlCatchAllTest and
Mvel2UnportedTest. Move tests that genuinely won't port, relabel tests
blocked by future work, fix achievable bugs, and file separate issues
for deep limitations.

## Reconciled Inventory (36 tests)

The issue originally claimed 45; the actual count is 36 after #580
enabled 14 operator tests and other issues resolved additional tests.

## Work Categories

### A. Mechanical Moves (7 tests)

Move to `Mvel2UnportedTest`:
1. `ControlFlowTest.functionCall` — def function declarations
2. `ControlFlowTest.multipleArgumentsInFunction` — def function declarations
3. `ControlFlowTest.recursiveFunction` — def function declarations
4. `StringTest.stringAppendSingleQuote` — single-quote string literals
5. `ImportTest.classAliasing` — class aliasing (`Foo244 = String`)
6. `OperatorTest.jira92` — null `>` comparison (Java semantics, not a bug)
7. `ControlFlowTest.jIRA140` — inline import with nonexistent classes

Move to `DrlCatchAllTest`:
8. `MVELTranspilerTest.testUncompiledMethod` — modify with cast expression

### B. Relabel for Future Work (4 tests)

Relabel with `@Disabled("blocked-by:#505 — requires pluggable infix operators")`:
1. `Antlr4MvelParserTest.testDotFreeExpr`
2. `Antlr4MvelParserTest.testDotFreeEnclosed`
3. `Antlr4MvelParserTest.testDotFreeEnclosedWithNameExpr`

Relabel with `@Disabled("blocked-by:#505 — HalfBinaryExpr rewriting")`:
4. `TypeResolveTest.testHalfBinaryExpr`

### C. Bug Fixes (7 tests)

**Null-relational NPE (3 parameterized tests):**
- `OperatorTest.relationalCompareWithNullPrimitiveWrappers`
- `OperatorTest.relationalCompareWithNullCharacter`
- `OperatorTest.relationalCompareWithNullBigNumbers`

These are parameterized tests with empty bodies. The existing non-null
relational tests (`relationalCompareNonNullPrimitives` etc.) work. The
null variants NPE because the generated code doesn't null-guard before
calling compareTo or using `<`/`>` operators on potentially null wrappers.

**Foreach transpilation NPE (3 tests):**
- `MVELTranspilerTest.testForeachWithoutComment`
- `MVELTranspilerTest.testForeachWithLineComment`
- `MVELTranspilerTest.testForeachWithQuoteInLineComment`

These have full test bodies. The foreach transpiler hits a null node
when processing comments in/around foreach loops.

**Static method override (1 test):**
- `MethodInvocationTest.staticMethodInvocation`

Has full body. `BRef.getSize("1234")` returns `ARef.getSize` result (0)
instead of `BRef.getSize` result (4). Static method resolution picks
the parent class method.

### D. `with` Edge Cases (3 tests)

All in `MutationBlockTest`, all empty bodies — need test code AND implementation:

1. `with2` — variable capture inside with body
2. `inlineWithImpliedThis` — leading-dot syntax (`.property`)
3. `newUsingWith` — nesting with inside map literal

### E. Limitation Fixes (3 tests)

These are achievable on this branch:

1. **`instanceCheckStringNotInteger`** (OperatorTest) — Java rejects
   `String instanceof Integer` at compile time. Fix: transpile impossible
   instanceof to `false` literal when types are provably incompatible.

2. **`nestedEnumFromJar`** (ImportTest) — Jar classloader doesn't find
   nested enum. Fix: ClassManager/URLClassLoader configuration for
   nested class resolution from JARs.

3. **`bigDecimalVariableCoercion`** (TypeCoercionTest) — int-to-BigDecimal
   assignment not valid Java. Fix: transpiler wraps int literal with
   `BigDecimal.valueOf()` or `new BigDecimal()`.

### F. Deferred Limitations (11 tests → new issues)

File separate issues for each, with improved `@Disabled` annotations:

| Test | New @Disabled label | Why deferred |
|------|-------------------|-------------|
| `testNullSafeFieldAccessExpr` | `blocked-by: javaparser-mvel TypeExtractor` | Cross-repo change |
| `testNullSafeMethodCallExpr` | `blocked-by: javaparser-mvel TypeExtractor` | Cross-repo change |
| `jIRA151d` | `void-method-expression` | Transpiler void detection needed |
| `jIRA165b` | `void-method-expression` | Transpiler void detection needed |
| `dynamicDeop` | `static-input-type: fundamental limitation` | MVEL3 compiles statically |
| `staleReflectiveCollectionAccessor` | `static-input-type: fundamental limitation` | MVEL3 compiles statically |
| `thisReference3` | `this-semantics: MVEL3 this refers to Evaluator` | Design decision needed |
| `unsignedShiftLeft` | `grammar: <<< not in Java/ANTLR` | Grammar extension needed |
| `testMultiLineStringLiteralAsMethodCallExpr` | `blocked-by: javaparser-mvel symbol resolver` | Cross-repo change |
| `parameterizedTypeInStrictMode` | `generics-erasure: map context loses type params` | Fundamental |
| `literalReduction` | `chained-or: not representable in Java` | No MVEL3 equivalent |

## Approach

1. Mechanical moves first (safe, no code changes beyond test relocation)
2. Relabel blocked tests
3. Bug fixes (each is independent)
4. `with` edge cases (need investigation + implementation)
5. Limitation fixes
6. File deferred issues

## References

- mvel/mvel#581 — focal issue
- mvel/mvel#505 — pluggable infix operators (blocks 4 tests)
- mvel/mvel#580 — importable operator functions (resolved 14 tests)
- `mvel3-core/src/test/java/org/mvel3/tck/` — test source directory
- `mvel3-core/src/test/java/org/mvel3/tck/Mvel2UnportedTest.java` — target for unportable tests
- `mvel3-core/src/test/java/org/mvel3/tck/DrlCatchAllTest.java` — target for DRL tests
