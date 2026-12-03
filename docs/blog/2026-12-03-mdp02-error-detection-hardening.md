---
layout: post
title: "MVEL3 Error Detection Hardening"
date: 2026-12-03
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, error-handling, exceptions, testing, alpha]
series: issue-502-error-detection-hardening
---

# MVEL3 Error Detection Hardening

The issue that prompted this work was straightforward: when the compiled path
couldn't handle an MVEL expression, the user got javac errors about generated
class names and internal JDK types. `ImmutableCollections.ListN is not public`
tells you nothing about what went wrong in your MVEL expression. The fix
turned out to touch every layer of the compilation pipeline.

## The Exception Problem

MVEL3's compilation pipeline has five stages — validation, ANTLR parse, AST
conversion, rewriting, and javac compilation. Each stage was throwing
whatever exception type was convenient: raw `RuntimeException` from the ANTLR
parser, `IllegalStateException` from the rewriter, `KieMemoryCompilerException`
from javac, `ParseProblemException` from JavaParser. None carried the original
MVEL expression or position.

I wanted a user who writes `x !. y` and gets an error to see their expression
in the error message, with line and column pointing at the problem. Not a
stack trace ending in `GeneratorEvaluator___0.java (15:64)`.

![Exception hierarchy](images/exception-hierarchy.svg)

`MVELException` is the common base. Every exception in the hierarchy carries
the original MVEL expression string and the position (line/column) where the
problem was detected. The ANTLR parse tree has the positions; we propagate
them through the pipeline. `InterpreterException` and `ClassFilterException`
were re-parented under the same base — they already had position fields, so
the change was mechanical.

## Cleaning Up Generated Class Names

When javac does fail (early detection can't catch everything), the error
message used to reference the generated evaluator class:

```
[org/mvel3/GeneratorEvaluator___0.java (15:64) : incompatible types]
```

`SourcePositionMap.cleanJavacErrors()` strips these references. The user
now sees the compilation error without the generated-code noise.

![Error handling pipeline — before and after](images/error-handling-pipeline.svg)

## The Post-Increment Puzzle

The post-increment bug was more interesting than it looked. `x++` on the
compiled path was returning 6 instead of 5 — the new value instead of the
old. I expected a simple rewriter bug, but the actual root cause was a
deliberate design decision that created a semantic conflict.

The compiled path needs to write the new value back to the context map.
`MVELToJavaRewriter.ensurePrefixForm()` was converting `x++` to `++x` so
that `map.put("x", ++x)` would write the correct new value. That solved the
write-back problem but broke the return semantics — `++x` returns the new
value, not the old.

You can't do both in one expression. `map.put("x", x++)` writes the old
value (wrong for the map) but returns the old value (right for the
expression). `map.put("x", ++x)` writes the new value (right for the map)
but returns the new value (wrong for the expression).

The fix: dedicated helpers — `MVEL.postIncrementMap(map, "x", x)` stores
`x + 1` in the map and returns `x`. Separates the two concerns without
needing multi-statement code generation in the AST.

## Lambda Persistence: The Silent Cascading Failure

The lambda persistence corruption was the kind of bug that makes you
question your test infrastructure. All compiled tests would suddenly fail
with `ParseProblemException: Found "x" <IDENTIFIER>` — a parse error that
had nothing to do with the expressions being tested.

The cause: `LambdaRuntime` persists a `lambda-registry.dat` snapshot of
compiled lambda metadata. When a compilation error occurred during a test
run, the snapshot could contain corrupted method declaration strings.
Subsequent runs loaded the corrupted snapshot, tried to parse the bad
entries, and threw before any test could execute.

The fix is two lines of code — catch the exception in
`LambdaRuntime.initialize()`, log a warning, and call
`resetAndRemoveAllPersistedFiles()`. The registry is a cache; losing it
just means recompilation on next use. What matters is that the runtime
recovers instead of staying broken.

## Cross-Path Consistency

The last piece was systematic: 58 tests that run the same expression on
both COMPILED and INTERPRETED and assert they produce identical results
or identical error types. Arithmetic, type coercion, string operations,
null comparisons, boolean logic, comparisons, bitwise operators,
collection operations, chained method calls, and invalid syntax.

All 58 pass. The two paths agree on everything tested. The known
inconsistencies — `List.of()` type inference exposing internal JDK types,
unicode escape handling — are documented and tested with concrete types
(`ArrayList`, `HashMap`) instead.

## What Remains

The 98 compiled-path feature gaps (statement blocks, block-body lambdas,
method references, etc.) are still skipped via `assumeTrue`. This issue
was about error quality, not feature parity — when something fails, the
error should be clear and actionable. The feature gaps are separate work.

The exception hierarchy is in place for when that work happens. Each new
feature implementation can throw `MVELTranspilerException` with expression
context instead of letting invalid generated code reach javac.
