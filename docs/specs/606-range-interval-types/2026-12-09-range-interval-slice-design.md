# Range/Interval Types with Slice Syntax — Design Spec

**Issue:** mvel/mvel#606
**Date:** 2026-12-09
**Status:** Draft
**Depends on:** #577 (units), #602 (derived dimensions), #603 (points vs quantities) — all closed

## Overview

Two capabilities, one stable and one experimental:

1. **Range literals** _(stable)_ — first-class `Range<T>` and `Progression<T>` types with `..`, `..<`, `step`, and `in` operator
2. **Collection/string slicing** _(experimental)_ — range operators inside bracket expressions for slicing, with `^n` from-end indexing and `$` end-position arithmetic

### Maturity tiers

| Tier | Features | Meaning |
|------|----------|---------|
| **Stable** | `..`, `..<`, `step`, `Range<T>`, `Progression<T>`, `x in range` | Core API, committed |
| **Experimental** | `list[1..3]` slicing, `^n` from-end, `$` end-position, omitted bounds, step-in-brackets, slice assignment, negative step reversal | For evaluation — syntax and semantics may change or be removed based on feedback |

Experimental features are implemented and usable but carry no backward-compatibility guarantee. They exist to gather real-world feedback on whether the syntax is natural and the edge cases manageable.

## 1. Range Literals

### Syntax

```mvel
1..10                          // Range<Integer> — closed [1, 10]
1..<10                         // Range<Integer> — half-open [1, 10)
5m..10m                        // Range<Quantity<Length>> — dimension-safe
0celsius..100celsius           // Range<Point<Temperature>>
1..10 step 2                   // Progression<Integer> — 1, 3, 5, 7, 9
5s..30s step 5s                // Progression<Quantity<Time>> — 5s, 10s, ... 30s
```

### Membership testing

```mvel
x in 1..10                    // true if x >= 1 && x <= 10
temperature in 0celsius..100celsius
```

### Transpiler lowering

| MVEL | Java |
|------|------|
| `1..10` | `Range.closed(1, 10)` |
| `1..<10` | `Range.closedOpen(1, 10)` |
| `5m..10m` | `Range.closed(m("5"), m("10"))` |
| `1..10 step 2` | `Progression.of(1, 10, 2)` |
| `x in 1..10` | `Range.closed(1, 10).contains(x)` |

### Type safety

Endpoints must be type-compatible. The existing unit type system enforces dimension checking:

- `5m..10s` → compile error (Length vs Time)
- `5m..10m step 3s` → compile error (step dimension must match range)
- `0celsius..100celsius` → `Range<Point<Temperature>>` (physically meaningful)

### Variables in ranges

All positions accept arbitrary expressions, not just literals:

```mvel
start..end                     // variables
getMin()..getMax()             // method calls
a + 1 .. b * 2                // arithmetic expressions
start..end step computeStep()  // variable step
```

## 2. Collection and String Slicing

### Basic slicing with `..` and `..<`

```mvel
list[1..3]                     // elements at indices 1, 2, 3 (inclusive)
list[1..<3]                    // elements at indices 1, 2 (exclusive end)
"hello"[1..3]                  // "ell"
"hello"[1..<3]                 // "el"
```

Inclusive `..` is consistent with range semantics (`5m..10m` includes `10m`) and Kotlin convention.

### Omitted bounds

```mvel
list[..3]                      // first 4 elements (indices 0..3)
list[2..]                      // from index 2 to end
list[..]                       // full copy
list[..<3]                     // first 3 elements (indices 0, 1, 2)
```

### From-end indexing: `^n` operator

`^n` is a unary prefix operator meaning "n positions from the end." It creates a typed from-end index, not a negative integer — accidental negative indices throw instead of silently wrapping.

```mvel
list[^1]                       // last element
list[^2]                       // second-to-last
list[^3..]                     // last 3 elements
list[1..^1]                    // all except first and last
list[1..^0]                    // from index 1 to end (^0 = end position)
```

`^0` is the end position (past the last element — equivalent to `$`). As a standalone index, `list[^0]` throws `IndexOutOfBoundsException`. As a range bound: `^0` is only valid with `..<` (exclusive end) — `list[1..<^0]` means "from 1 to end." Using `^0` with inclusive `..` is a compile error because the inclusive +1 adjustment would exceed the collection bounds. For "from index to end" with inclusive `..`, use omitted bounds: `list[1..]`.

### End-position arithmetic: `$`

`$` represents the collection's size inside bracket expressions. It supports arbitrary arithmetic for cases `^n` can't express.

```mvel
list[$-1]                      // last element (same as list[^1])
list[$/2]                      // middle element
list[$-3..]                    // last 3 (same as list[^3..])
list[$/4 .. $/2]               // second quarter
"hello"[$-1]                   // 'o'
```

`^n` is sugar for `$-n`. Both are available — `^n` for the common shorthand, `$` for arbitrary arithmetic.

### Step inside brackets

```mvel
list[0..<10 step 2]            // every other element in range
list[.. step 3]                // every 3rd element
list[^6.. step 2]              // every other from last 6
list[.. step -1]               // reversed copy
list[.. step -2]               // every other, reversed
```

Negative step reverses iteration direction, matching Python's `list[::-1]` convention.

### Return semantics: copy

Slices always return a new independent collection (or string). Mutations to the returned slice do not affect the original.

```mvel
var sub = list[1..3];
sub.add("x");                  // does NOT modify original list
```

### Slice assignment

Assigning to a slice replaces the range of elements in the original collection.

```mvel
list[1..3] = [10, 20, 30]     // replace elements at indices 1, 2, 3
list[1..<3] = [10, 20]        // replace elements at indices 1, 2
list[^3..] = newTail           // replace last 3 elements
```

The replacement collection may differ in length from the replaced range — the list grows or shrinks accordingly (matching Python behaviour).

## 3. Grammar Changes

### New lexer tokens (Mvel3Lexer.g4)

```
RANGE       : '..' ;           // must be ordered before ELLIPSIS ('...')
RANGE_EXCL  : '..<' ;
STEP        : 'step' ;        // contextual keyword
CARET       : '^' ;           // reuses existing XOR token — see disambiguation below
DOLLAR      : '$' ;           // end-position value, only valid inside bracket expressions
```

**Lexer ordering note:** ANTLR uses rule order (not length) for disambiguation when tokens share a prefix. Rules must appear in this order: `RANGE_EXCL` (`..<`) before `ELLIPSIS` (`...`) before `RANGE` (`..`) before `DOT` (`.`). Both `..<` and `...` start with `..` — the first matching rule wins.

**`^` disambiguation:** `^` is already the XOR binary operator. The parser disambiguates by position: unary prefix `^` (no left operand in expression context) = from-end operator; binary `^` (with left operand) = XOR. ANTLR's left-recursive expression rule tries binary alternatives before unary prefix, so `a ^ b` is always XOR and `^b` is always from-end.

**`$` scope restriction:** `$` is only valid inside bracket expressions (`[...]`). The grammar places it in `primary`, but the rewriter rejects `$` outside of bracket context with a compile error. Outside brackets, `$` has no meaning — it is not a general-purpose expression.

**`$` as identifier conflict:** `JavaLexer.g4` includes `$` in the `Letter` fragment, so `$` alone currently lexes as an identifier. `$` as a bare variable name is valid Java but rare. In Drools, `$` is a conventional binding-variable prefix (`$a : Event()`), but `$` alone is not used. The lexer must prioritise the `DOLLAR` token over `IDENTIFIER` when `$` appears standalone inside brackets. Variables named `$` (if any) must be renamed — this is a minor breaking change.

### New parser rules (Mvel3Parser.g4)

```
// Range expression — between shift (level 10) and relational (level 9)
expression
    : expression RANGE expression (STEP expression)?    #RangeExpression
    | expression RANGE_EXCL expression (STEP expression)? #RangeExclExpression
    ;

// From-end index — primary expression level
expression
    : CARET expression                                  #FromEndExpression
    ;

// End-position — primary expression level
primary
    : DOLLAR                                            #EndPositionExpression
    ;
```

**Precedence:** Range operators (`..`, `..<`) sit between shift and relational operators. This means `a + 1 .. b * 2` parses as `(a + 1) .. (b * 2)` — arithmetic binds tighter than range, which binds tighter than comparisons.

### Bracket expression extension

The existing `SquareBracketExpression` rule (`expression '[' expression ']'`) already accepts any expression inside brackets. Range expressions inside brackets are parsed by the standard expression rule — no special bracket-range grammar needed.

Omitted bounds require additional alternatives:

```
expression
    : expression '[' RANGE expression (STEP expression)? ']'       #SlicePrefixExpression
    | expression '[' expression RANGE (STEP expression)? ']'       #SlicePostfixExpression
    | expression '[' RANGE (STEP expression)? ']'                  #SliceFullExpression
    ;
```

## 4. AST Nodes and Visitor Converters

### New AST nodes (JavaParser extensions)

| Node | Fields | Purpose |
|------|--------|---------|
| `RangeExpr` | `begin`, `end`, `step`, `inclusive` | Range literal `a..b` / `a..<b` |
| `FromEndExpr` | `operand` | `^n` from-end index |
| `EndPositionExpr` | — | `$` end-position value |

### New converters (Mvel3ToJavaParserVisitor)

| Converter | Input | Output |
|-----------|-------|--------|
| `RangeExpressionConverter` | `#RangeExpression` | `RangeExpr(begin, end, step, inclusive=true)` |
| `RangeExclExpressionConverter` | `#RangeExclExpression` | `RangeExpr(begin, end, step, inclusive=false)` |
| `FromEndExpressionConverter` | `#FromEndExpression` | `FromEndExpr(operand)` |
| `EndPositionExpressionConverter` | `#EndPositionExpression` | `EndPositionExpr()` |

### Rewriter extensions (MVELToJavaRewriter)

The rewriter handles range and slice lowering in two contexts:

**Standalone ranges** (not inside brackets):
- `RangeExpr` → `Range.closed(begin, end)` or `Range.closedOpen(begin, end)`
- `RangeExpr` with step → `Progression.of(begin, end, step)`

**Bracket slicing** (range inside `SquareBracketExpression`):
- Extend `rewriteArrayAccessExpr` to detect when the index expression is a `RangeExpr`
- Emit `new ArrayList<>(target.subList(begin, end))` for lists
- Emit `target.substring(begin, end)` for strings
- Resolve `FromEndExpr` to `target.size() - n` / `target.length() - n`
- Resolve `EndPositionExpr` to `target.size()` / `target.length()`

**Slice assignment** (range on left side of `AssignExpr`):
- Extend `processAssignExpr` to detect when target is a bracketed range
- Emit `{ target.subList(begin, end).clear(); target.addAll(begin, value); }`

## 5. Runtime Types

### Range\<T\>

`Range<T>` represents a closed or half-open interval. `T` is bounded by `Comparable<T>` for the general case. For `Quantity<D>` and `Point<D>` (which don't implement `Comparable`), Range provides overloaded factory methods that use SI-value comparison internally.

```java
public sealed interface Range<T> {
    T begin();
    T end();
    boolean isInclusive();
    boolean contains(T value);
    boolean intersects(Range<T> other);
    Range<T> union(Range<T> other);
    Range<T> intersection(Range<T> other);
    boolean isEmpty();

    // General-purpose: T must be Comparable
    static <T extends Comparable<T>> Range<T> closed(T begin, T end);
    static <T extends Comparable<T>> Range<T> closedOpen(T begin, T end);

    // Unit-aware: dimension-safe, uses SI-value comparison
    static <D extends Dimension> Range<Quantity<D>> closed(Quantity<D> begin, Quantity<D> end);
    static <D extends Dimension> Range<Point<D>> closed(Point<D> begin, Point<D> end);
}
```

### Progression\<T\>

`Progression<T>` is an iterable range with a step. Implements `Iterable<T>` for use in for-each loops. The step type matches the element type — for `Quantity<D>` ranges, the step is also `Quantity<D>` (enforced at compile time by dimension checking).

```java
public final class Progression<T> implements Iterable<T> {
    private final T begin;
    private final T end;
    private final T step;
    private final boolean inclusive;

    // Restricted to types that support additive arithmetic
    public static Progression<Integer> of(int begin, int end, int step);
    public static Progression<Long> of(long begin, long end, long step);
    public static Progression<Double> of(double begin, double end, double step);
    public static Progression<BigDecimal> of(BigDecimal begin, BigDecimal end, BigDecimal step);
    public static <D extends Dimension> Progression<Quantity<D>> of(
        Quantity<D> begin, Quantity<D> end, Quantity<D> step);

    // No generic T factory — Comparable<T> doesn't guarantee addition.
    // Overflow/infinite loop protection: throws if step is zero
}
```

For-loop iteration: `for (x : 5m..10m step 1m)` — `x` is `Quantity<Length>`, iterates 5m, 6m, 7m, 8m, 9m, 10m.

### Array slicing

For Java arrays (`int[]`, `String[]`, etc.), slicing returns a new array of the same type via `Arrays.copyOfRange()`. Primitive arrays stay primitive — no boxing to `List<Integer>`.

```java
int[] arr = {1, 2, 3, 4, 5};
arr[1..3]      // → Arrays.copyOfRange(arr, 1, 4) → int[]{2, 3, 4}
arr[^2..]      // → Arrays.copyOfRange(arr, arr.length-2, arr.length) → int[]{4, 5}
```

Slice assignment is not supported for arrays (fixed length).

## 6. `in` Operator Binding for Ranges

The `in` operator for ranges is handled by **direct rewriter detection**, not the InfixOperator SPI. The existing `OperatorRegistry` doesn't support overloaded dispatch (registering two operators with the same name throws `IllegalArgumentException`), so a second `@InfixOperator("in")` class can't coexist with the existing `ContainsOperator`.

**Dispatch strategy:** In `rewriteInfixOperator()`, before looking up the operator in the registry, check if the right-hand operand's resolved type is `Range<T>`. If so, emit a direct `Range.contains()` call and skip the SPI entirely:

```java
// In MVELToJavaRewriter.rewriteInfixOperator():
if ("in".equals(operatorName) && isRangeType(rightType)) {
    // Direct rewrite: x in range → range.contains(x)
    return new MethodCallExpr(right, "contains", new NodeList<>(left));
}
// Otherwise: fall through to OperatorRegistry lookup (Collection, etc.)
```

**Dispatch flow:** `temperature in 0celsius..100celsius` parses as `InfixOperatorExpression(temperature, "in", RangeExpr(...))`. The rewriter:
1. Evaluates the right-hand `RangeExpr` to `Range.closed(celsius("0"), celsius("100"))`
2. Resolves the right-hand type to `Range<Point<Temperature>>`
3. Detects Range type → emits `Range.closed(celsius("0"), celsius("100")).contains(temperature)`
4. Does NOT go through OperatorRegistry

Type checking is compile-time: the transpiler verifies that the left operand's type matches the range's element type. `intValue in 5m..10m` is a compile error (Integer vs Quantity<Length>).

## 7. Transpilation Examples

### Complete lowering table

| MVEL | Java | Context |
|------|------|---------|
| `1..10` | `Range.closed(1, 10)` | standalone |
| `1..<10` | `Range.closedOpen(1, 10)` | standalone |
| `5m..10m` | `Range.closed(m("5"), m("10"))` | unit range |
| `1..10 step 2` | `Progression.of(1, 10, 2)` | progression |
| `x in 1..10` | `Range.closed(1, 10).contains(x)` | membership (direct rewrite, not SPI) |
| `list[1..3]` | `new ArrayList<>(list.subList(1, 4))` | inclusive slice |
| `list[1..<3]` | `new ArrayList<>(list.subList(1, 3))` | exclusive slice |
| `list[..3]` | `new ArrayList<>(list.subList(0, 4))` | prefix slice |
| `list[2..]` | `new ArrayList<>(list.subList(2, list.size()))` | postfix slice |
| `list[..]` | `new ArrayList<>(list)` | full copy |
| `list[^1]` | `list.get(list.size() - 1)` | from-end index |
| `list[^3..]` | `new ArrayList<>(list.subList(list.size()-3, list.size()))` | from-end slice |
| `list[1..^1]` | `new ArrayList<>(list.subList(1, list.size()))` | mixed slice (inclusive of last) |
| `list[$-1]` | `list.get(list.size() - 1)` | end arithmetic |
| `list[$/2]` | `list.get(list.size() / 2)` | end arithmetic |
| `list[.. step 2]` | runtime helper: stride selection | step slice |
| `list[.. step -1]` | `Collections.reverse(new ArrayList<>(list))` | reverse |
| `"hello"[1..3]` | `"hello".substring(1, 4)` | string slice → String |
| `"hello"[^3..]` | `"hello".substring("hello".length()-3)` | string from-end → String |
| `"hello"[^1]` | `"hello".charAt("hello".length()-1)` | single char index → char |
| `list[1..3] = x` | `{list.subList(1,4).clear(); list.addAll(1, x);}` | slice assignment |

### Step slicing runtime helper

Step slicing (`list[0..<10 step 2]`) cannot be expressed as a single `subList` call. The transpiler emits a call to a runtime helper:

```java
MvelCollections.slice(list, 0, 10, 2, false)  // start, end, step, inclusive
```

This helper handles positive and negative steps, from-end indices, and omitted bounds.

## 8. Edge Cases and Error Handling

### Out-of-bounds

- `list[^0]` as standalone index → `IndexOutOfBoundsException` (past the end)
- `list[1..^0]` → compile error (`^0` with inclusive `..` would exceed bounds; use `list[1..]` or `list[1..<^0]`)
- `list[10..20]` where list has 5 elements → `IndexOutOfBoundsException`
- Negative `^n` where n > list.size() → `IndexOutOfBoundsException`

### Empty ranges

- `list[3..2]` (start > end, no step) → empty list (not an error). Backward iteration requires an explicit negative step: `list[3..2 step -1]`
- `list[3..<3]` → empty list

### Step edge cases

- `step 0` → `IllegalArgumentException`
- Negative step reverses direction: `list[5..1 step -1]` → elements 5, 4, 3, 2, 1
- Negative step with start < end (e.g., `list[1..5 step -1]`) → empty list (no elements match the direction)

### Type mismatches

- `5m..10s` → compile error (dimension mismatch)
- `"hello"[1..3] = "xy"` → string slice assignment not supported (strings are immutable)
- `list[1..3] = "not a list"` → compile error (assignment source must be iterable)

## 9. Future Considerations

### OOPath integration

When OOPath is implemented, slicing inside path expressions (`/orders[1..3]/items`) will need integration. The range-inside-brackets grammar is compatible — OOPath would need to recognise range expressions as collection filters vs index selections.

### Interpreter support

Interpreter support for ranges and slicing is out of scope for the initial implementation. The `Mvel3InterpreterVisitor` will need visit methods for all new grammar rules but this is deferred to a follow-up issue. The compiled (transpiler) path is the primary target.

### Target expression multiple-evaluation

Slice transpilation references the target expression multiple times. `getList()[^3..]` naively transpiles to `getList().subList(getList().size()-3, getList().size())` — calling `getList()` three times. The rewriter must extract the target into a local variable when it is not a simple name expression:

```java
// getList()[^3..] transpiles to:
var __target = getList();
new ArrayList<>(__target.subList(__target.size()-3, __target.size()))
```

This is consistent with how the existing `rewriteArrayAccessExpr` should handle side-effecting target expressions.

## References

- [mvel/mvel#606](https://github.com/mvel/mvel/issues/606) — issue
- [mvel/mvel#577](https://github.com/mvel/mvel/issues/577) — unit-aware quantities (dependency)
- [mvel/mvel#602](https://github.com/mvel/mvel/issues/602) — derived dimension algebra (dependency)
- [mvel/mvel#603](https://github.com/mvel/mvel/issues/603) — points vs quantities (dependency)
- [mvel/mvel#505](https://github.com/mvel/mvel/issues/505) — pluggable infix operators (infrastructure)
- Kotlin ranges — `IntRange`, `..`, `..<`, `step`, `in`
- C# `System.Index` — `^n` from-end operator rationale
- D language — `$` end-position in array slices
- Python slicing — `list[start:stop:step]`, copy semantics
- Mvel3Parser.g4 line 67 — `SquareBracketExpression` rule
- SquareBracketExpressionConverter.java — current bracket-to-ArrayAccessExpr conversion
- MVELToJavaRewriter.java lines 1901-1928 — `rewriteArrayAccessExpr`
- OverloadRewriter.java — operator dispatch pattern for Quantity/Point
- InfixOperatorExpressionConverter.java — `in` operator parsing path
