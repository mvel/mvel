# Interpreter Parity: Range/Slice Features (#613)

## Problem

The compiled path (transpiler → javac → bytecode) supports range/interval types
from #606. The interpreted path (`Mvel3InterpreterVisitor`) does not — 12 TCK
dual-mode tests in `RangeTest.java` pass for COMPILED but fail for INTERPRETED.

## Approach

Add visitor methods to `Mvel3InterpreterVisitor` that produce the same runtime
objects (`Range`, `Progression`) and perform the same slice operations
(`subList`, `substring`, `copyOfRange`, `MvelCollections.slice`) that the
compiled path generates code for.

## Context Resolution: `$` and `^n`

`FromEndExpr` (`^1`) and `EndPositionExpr` (`$`) need the target's size to
resolve. The interpreter evaluates expressions bottom-up, so the target isn't
available when visiting an index sub-expression.

**Solution:** Thread target via `EvalContext`. Before evaluating the index
expression in bracket/slice visitors, call `evalContext.setIndexTarget(target)`.
Then:
- `visitEndPositionExpression` returns `size(target)` as an integer
- `visitFromEndExpression` returns `size(target) - n` as an integer

This handles `$ - 1` naturally — the binary op gets real numbers with no
marker types needed. The target is cleared after index evaluation.

## Visitor Methods

### New visitors

| Visitor | Input | Output |
|---------|-------|--------|
| `visitRangeExpression` | `1..10` or `1..10 step 2` | `Range.closed(1, 10)` or `Progression.of(1, 10, 2)` |
| `visitRangeExclExpression` | `1..<10` | `Range.closedOpen(1, 10)` |
| `visitFromEndExpression` | `^n` | `indexTarget.size() - n` (integer) |
| `visitEndPositionExpression` | `$` | `indexTarget.size()` (integer) |
| `visitSlicePrefixExpression` | `list[..3]` | `subList(0, 4)` / `substring(0, 4)` |
| `visitSlicePrefixExclExpression` | `list[..<3]` | `subList(0, 3)` / `substring(0, 3)` |
| `visitSlicePostfixExpression` | `list[2..]` | `subList(2, size)` / `substring(2)` |
| `visitSliceFullExpression` | `list[..]` | `new ArrayList<>(list)` / full copy |

### Modified visitors

| Visitor | Change |
|---------|--------|
| `visitSquareBracketExpression` | When index evaluates to `Range` → slice the target. When index evaluates to a from-end resolved integer → existing path handles it. |
| `visitInfixOperatorExpression` | When operator is `in` and RHS is `Range` → `range.contains(lhs)` |

## Slice Lowering

For bracket expressions where the index is a `Range` (e.g. `list[1..3]`):

| Target type | No step | With step |
|-------------|---------|-----------|
| `List` | `new ArrayList<>(list.subList(start, end))` | `MvelCollections.slice(list, start, end, step, inclusive)` |
| `String` | `str.substring(start, end)` | `MvelCollections.sliceString(str, start, end, step, inclusive)` |
| `Array` | `Arrays.copyOfRange(arr, start, end)` | Not needed (no TCK test) |

Inclusive ranges add 1 to end index to convert to Java's exclusive APIs.

## EvalContext Changes

Add to `EvalContext`:
- `void setIndexTarget(Object target)` — sets the current indexing target
- `Object getIndexTarget()` — returns it
- `void clearIndexTarget()` — clears after index evaluation

## Helper: `sizeOf(Object target)`

A static method in the visitor:
- `List` → `list.size()`
- `String` → `str.length()`
- `Array` → `Array.getLength(arr)`

Used by `visitFromEndExpression` and `visitEndPositionExpression`.

## Testing

Remove `names = "COMPILED"` restriction from `@EnumSource` on the 12 runtime
TCK tests in `RangeTest.java`. All should pass for both `COMPILED` and
`INTERPRETED`.

## References

- `Mvel3InterpreterVisitor.java` — the file being modified
- `MVELToJavaRewriter.java` — compiled path reference implementation
- `MvelCollections.java` — slice/sliceString utility
- `Range.java`, `Progression.java` — runtime types
- `RangeTest.java` — existing TCK tests
- `Mvel3Parser.g4` — grammar rules for range/slice/from-end/$
- Issue #606 — parent range feature
