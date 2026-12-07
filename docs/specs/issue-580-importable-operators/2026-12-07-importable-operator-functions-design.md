# Importable Operator Functions — Design Spec

**Issue:** mvel/mvel#580
**Branch:** issue-580-importable-operators
**Date:** 2026-12-07

## Summary

Implement MVEL2's custom operators (`soundslike`, `strsim`, `isdef`, `convertable_to`)
as importable static methods in `org.mvel3.operators`. These are usable immediately via
function-call syntax; infix syntax (`a soundslike b`) comes later with #505.

## Package & Class Structure

New package: `org.mvel3.operators` in `mvel3-core`.

| Class | Visibility | Purpose |
|-------|-----------|---------|
| `Operators` | public | Static methods for all four operators |
| `Soundex` | package-private | Knuth's Soundex algorithm (ported from MVEL2) |

## API

All methods are `public static` on `Operators`:

```java
public static boolean soundslike(String a, String b)
public static float strsim(String a, String b)
public static boolean isdef(String varName, Map<?, ?> context)
public static boolean convertableTo(Object value, Class<?> type)
```

Users import via `addStaticImport("org.mvel3.operators.Operators.soundslike")` etc.

## Implementation

### soundslike

Delegates to `Soundex.soundex(a).equals(Soundex.soundex(b))`.

`Soundex` is a direct port of `org.mvel2.util.Soundex` — Knuth's American Soundex
algorithm producing a 4-character code. Two strings "sound alike" when their codes match.

Null handling: returns `false` if either argument is null.

### strsim

Port of `org.mvel2.util.ParseTools.similarity()`. Positional character comparison:
counts matching characters at corresponding positions, divides by the length of the
longer string. Returns a `float` from 0.0 (no match) to 1.0 (identical).

Null handling: returns 1.0f if both null, 0.0f if exactly one is null.

### isdef

```java
return context != null && context.containsKey(varName);
```

Checks whether a variable name exists as a key in the given map. This is the MVEL3
equivalent of MVEL2's `VariableResolverFactory.isResolveable()` for MAP context.

### convertableTo

Checks runtime type convertibility:

1. If `value` is null, return `false`
2. If `type.isInstance(value)`, return `true` (handles reference assignability)
3. If `type` is a primitive wrapper or primitive class, check widening primitive
   conversions using a static lookup table:
   - byte → short, int, long, float, double
   - short → int, long, float, double
   - char → int, long, float, double
   - int → long, float, double
   - long → float, double
   - float → double

## Tests (14)

All tests are in `mvel3-core/src/test/java/org/mvel3/tck/`.

The existing disabled tests have empty bodies — each must be written from scratch
using function-call syntax with static imports.

### OperatorTest — soundex (5 tests)

| Test | Expression | Expected |
|------|-----------|----------|
| `soundex()` | `soundslike("Robert", "Rupert")` | `true` |
| `soundex2()` | `soundslike("cat", "kat")` | `true` |
| `soundex3()` | `soundslike("Mark", "Marque")` | `true` |
| `soundex4()` | `soundslike("cat", "dog")` | `false` |
| `soundex5()` | `soundslike("hello", "jello")` | `false` |

### OperatorTest — similarity (1 test)

| Test | Expression | Expected |
|------|-----------|----------|
| `similarity1()` | `strsim("foobar", "fubar") > 0.0` | `true` |

### OperatorTest — isdef (6 tests)

Tests use MAP context. The variable map is passed as the second argument.

| Test | Expression | Expected |
|------|-----------|----------|
| `isDefOperator()` | `isdef("name", ctx)` where ctx has "name" | `true` |
| `isDefOperator2()` | `isdef("missing", ctx)` where ctx lacks "missing" | `false` |
| `isDefOperator3()` | `isdef("name", ctx) && name == "Mark"` | `true` (name="Mark") |
| `isDefOperator4()` | `!isdef("missing", ctx)` | `true` |
| `isDefOperator5()` | `isdef("name", ctx) ? name : "default"` | `"Mark"` |
| `isDefOperator6()` | `isdef("x", ctx) && isdef("y", ctx)` | `true` (both present) |

Note: exact expressions will be refined during implementation based on what the
transpiler can resolve. The `ctx` argument will be the context map variable
available in the expression scope.

### OperatorTest — convertableTo (1 test)

| Test | Expression | Expected |
|------|-----------|----------|
| `convertableTo()` | `convertableTo(42, java.lang.String.class)` | `false` |

### ControlFlowTest — ternaryIsdef (1 test)

| Test | Expression | Expected |
|------|-----------|----------|
| `ternaryIsdef()` | `isdef("name", ctx) ? name : "unknown"` | `"Mark"` |

## Approach

1. Create `Soundex` class in `org.mvel3.operators` (port from MVEL2)
2. Create `Operators` class with four static methods
3. Rewrite all 14 test methods with function-call syntax and static imports
4. Remove `@Disabled` annotations
5. Verify all tests pass

## Limitations

- `isdef` only works with explicit map argument — no implicit context resolution
- `convertableTo` covers assignability and primitive widening only — no custom converter
  registration (unlike MVEL2's `DataConversion`)
- `strsim` uses positional character comparison (MVEL2's algorithm), not Levenshtein
  or Jaro-Winkler

## References

- mvel/mvel#580 — issue
- mvel/mvel#505 — pluggable infix operators (future, enables `a soundslike b` syntax)
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/Soundex.java` — MVEL2 Soundex
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/ParseTools.java:1962` — MVEL2 similarity
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/ast/IsDef.java` — MVEL2 isdef
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/ast/Convertable.java` — MVEL2 convertable_to
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/DataConversion.java:105` — MVEL2 canConvert
