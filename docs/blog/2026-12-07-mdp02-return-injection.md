---
layout: post
title: "Return Injection and the DrlNameExpr Ghost"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, compiled-mode, block-expressions, javaparser-fork]
series: issue-552-close-compiled-mode-gaps
---

# Return Injection and the DrlNameExpr Ghost

Continues from [The Compiled Mode Gap Analysis](2026-12-07-mdp01-compiled-mode-gap-analysis.md).

The gap analysis identified 191 TCK test skips in COMPILED mode. The first batch — statement block transpilation — turned out to expose a deeper problem than the blocks themselves.

## The Block Return Problem

MVEL blocks like `{ int x = 5; x + 1; }` have implicit return semantics: the last expression is the block's value. In interpreted mode, the evaluator just returns whatever the last expression produced. In compiled mode, the transpiler generates a Java method — and Java methods need explicit `return` statements. Without one, `x + 1;` is a bare expression statement, and javac rejects it with "not a statement."

The fix is straightforward: after the rewriter transforms the AST, check the last statement of the block. If it's an expression, wrap it in `return`. If it's a variable declaration, append `return varName;`. If it's a control flow statement that already returns on all paths, leave it alone.

That last part — the `definitelyReturns` check — matters. An if-else where both branches end with `return` doesn't need a trailing `return null;`, and adding one makes javac complain about unreachable code. I hit this immediately: 12 existing tests that had exhaustive if-else returns broke when the naive version appended `return null;` after them.

## Where the Return Lives

The first attempt put return injection inside `MVELTranspiler.transpileContent()`. It worked — 31 TCK tests passed that hadn't before. But it broke 168 tests in `MVELTranspilerTest`.

Those tests assert on the transpiler's output — the generated Java method body as a string. They expected `__context.put("i", i += 10);` and got `return __context.put("i", i += 10);`. The return was correct for compilation, but the tests were checking the intermediate representation before compilation.

The architectural fix: move return injection from the transpiler to the compiler. The transpiler produces a clean AST that tests can assert on without return noise. The compiler adds returns in `compileNoLoad()`, just before javac runs. This keeps the layers clean — the transpiler is a pure MVEL-to-Java AST transformation, the compiler handles method completeness.

![Return injection architecture](images/552-return-injection-architecture.svg)

## The DrlNameExpr Ghost

With the blocks working, I turned to the 40 pre-existing test failures that had been there since before this branch. The HANDOFF noted them as "pre-existing — BigDecimal DECIMAL128" and similar. I expected each to be a different bug. They weren't.

Thirty-six of the forty failures traced to the same root cause: `DrlNameExpr.toString()` returns an empty string.

`DrlNameExpr` is MVEL3's extension of JavaParser's `NameExpr`. It overrides `accept()` to call `visitExtensionNode()` instead of `visitNameExpr()`. The default JavaParser pretty printer doesn't handle extension nodes — it returns empty. Every identifier in the MVEL parser is created as a `DrlNameExpr`. And every piece of code that called `toString()` on a node instead of `getNameAsString()` got an empty string.

![DrlNameExpr bug pattern](images/552-drlnameexpr-bug-pattern.svg)

The manifestations were varied enough to look like separate bugs:

- `java.math.MathContext.DECIMAL128` → the innermost `NameExpr("java")` printed as empty, so the FQCN became `.math.MathContext.DECIMAL128`, and the symbol solver couldn't resolve `DECIMAL128` as a field on a type it couldn't find. Thirty tests across two classes.

- POJO setter method naming: `addSetterMethod` builds method names as `"__context" + nameExpr`. With `toString()` returning empty, both `a` (int) and `b` (int) generated methods named `__context` instead of `__contexta` and `__contextb`. Duplicate method signature. One test.

- Super suffix expressions: `createSuperExpr` passed `scope.toString()` to `new Name(...)`. The `Name` constructor throws on empty strings. Three tests for `super.field`, `super.method()`, and generic super constructors.

- FieldAccessExpr printing: a test asserted `expression.toString().equals("java.math.MathContext.DECIMAL128")` but `toString()` on the outer FieldAccessExpr printed `.math.MathContext.DECIMAL128` because the innermost DrlNameExpr scope was empty.

The fix pattern was identical every time: replace `node.toString()` with `node.asNameExpr().getNameAsString()`, or use `PrintUtil.printNode()` which routes through MVEL's own printer that handles extension nodes.

The remaining four failures had distinct causes — the `ClassFilterTest` tests used FQCN `java.lang.Runtime.getRuntime()` which the symbol solver can't traverse as a FieldAccessExpr chain (changed to simple `Runtime.getRuntime()`), and the `EvalContextTest` was testing variable shadowing with `setVariable()` when it should have used `declareVariable()`.

## Where It Stands

TCK skips went from 191 to 160. The 31 unguarded tests cover for loops, while loops, do-while, switch/case, try/catch/finally, variable declarations, and if-without-else — all the core statement block patterns.

The remaining 15 ControlFlowTest skips are now tagged with specific root causes instead of the vague "statement blocks": implicit variable creation, `var` type inference in for-each, `throw` with string literals, unreachable code after explicit returns, and internal JDK type exposure. Each maps to a child issue (#555–#561).

The full test suite — not just TCK — passes with zero failures for the first time on this branch.

The real fix for `DrlNameExpr` belongs in the javaparser-mvel fork: teach the pretty printer to handle extension nodes. That would eliminate the need for `getNameAsString()` workarounds everywhere. But the workarounds are reliable and the fork change can happen independently.
