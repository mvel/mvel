---
layout: post
title: "Removing MVEL from JavaParser's Base Classes"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [javaparser-mvel, generators, fork-diff, visitors, metamodel, symbol-solver]
---

# Removing MVEL from JavaParser's Base Classes

The javaparser-mvel fork has carried MVEL nodes inside JavaParser's core infrastructure since the beginning. Every MVEL node — InlineCastExpr, DrlNameExpr, NullSafeFieldAccessExpr, all thirty of them — was registered in `ALL_NODE_CLASSES`, which meant the generators injected MVEL visit methods into base CloneVisitor, EqualsVisitor, HashCodeVisitor, and thirteen other visitor files. Expression.java gained twenty-odd `isInlineCastExpr()` / `asInlineCastExpr()` methods. JavaParserMetaModel registered every MVEL node alongside the standard Java ones. The fork diff across these base files was around 4,500 lines.

Every upstream JavaParser release required rebasing across all of them.

The generator extension mode from #511 built the infrastructure to generate MVEL visitors as separate extension classes — MvelCloneVisitor extends CloneVisitor, MvelEqualsVisitor extends EqualsVisitor, and so on. What it didn't do was the final step: actually removing the MVEL entries from the base generator lists.

That's what #515 does. Remove thirty node registrations from `ALL_NODE_CLASSES`. Generate standalone `MvelMetaModel` and `DrlMetaModel` as static registries. Generate `MvelExpressions` and `DrlExpressions` as static utility classes replacing the instance type-casting methods. After regeneration, the base visitor files have zero MVEL imports, zero MVEL methods.

![Before and after: base visitor files](images/515-three-layer-before-after.svg)

## What the generators exposed

The design looked clean on paper: remove nodes from the base list, extension generators handle the rest. In practice, the generated code is deeply tangled with the base infrastructure in ways the design didn't anticipate.

**The bootstrap problem.** MetaModelGenerator needs to compile javaparser-core before it can run (it uses reflection on the node classes). But javaparser-core can't compile when MVEL nodes reference `JavaParserMetaModel.inlineCastExprMetaModel` — a field that no longer exists after removing from `ALL_NODE_CLASSES`. I had to strip `getMetaModel()` from all thirty MVEL node classes to break the cycle, then regenerate. The generator needed static wildcard imports (`import static MvelMetaModel.*`) so DrlMetaModel could reference MvelMetaModel's fields without qualification.

**The stale code problem.** The base generators only add or update methods — they don't remove methods for nodes no longer in the metamodel. After regeneration, CloneVisitor still had all its MVEL visit methods. Expression.java still had all its MVEL type-casting methods. The MVEL node classes still had `@Generated` property setters referencing `ObservableProperty` enum values that the regenerated enum no longer contained. Each category needed its own cleanup pass.

**The clone/equals factory gap.** This was the big one. `Node.clone()` calls `accept(new CloneVisitor(), null)`. Every node class has a generated `clone()` method with this hardcoded instantiation. When MethodCallExpr clones itself and its scope happens to be a DrlNameExpr, the base CloneVisitor hits the default method on GenericVisitor — which throws `UnsupportedOperationException`. Same pattern for EqualsVisitor (singleton) and HashCodeVisitor (singleton).

The fix: pluggable factories. `CloneVisitor.create()` replaces `new CloneVisitor()`, backed by a static `Supplier<CloneVisitor>` that defaults to the base constructor. MVEL3 registers `MvelCloneVisitor::new` at startup. Same pattern for EqualsVisitor and HashCodeVisitor. Three files, fifteen lines of infrastructure. The CloneGenerator template changed one token: `new CloneVisitor()` → `CloneVisitor.create()`.

This is the smallest change that solves the problem, and it rebases cleanly — the factory is purely additive (new field, new method, existing signatures untouched). If upstream JavaParser never accepts it, the rebase surface is three files with no conflicts.

## Fixing the visitor layer gaps

After the initial removal, fourteen tests crashed and one failed. Fixing these revealed two distinct problems.

**The printer crash.** `MVELTranspiler.transpileContent()` logs the CompilationUnit before rewriting with `unit.toString()`. That calls `DefaultPrettyPrinterVisitor`, which no longer has MVEL visit methods. Any expression containing an `InfixOperatorExpr` node hit the default-throwing method and crashed. The fix: replace `unit.toString()` with `PrintUtil.printNode(unit)`, which routes through `MVELPrintVisitor` — the MVEL-aware printer that already existed and already handled `InfixOperatorExpr`. A secondary issue: `MVELPrintVisitor.visit(ArrayAccessExpr)` calls `calculateResolvedType()` to decide between `[i]` and `.get(i)` syntax. At the debug-log call site, the symbol resolver isn't injected yet. I guarded the call with a targeted catch — only the specific "not configured" messages, re-throwing anything else to avoid swallowing real resolution failures.

**The symbol solver crash.** The symbol solver's `PatternVariableVisitor` extends `GenericVisitorWithDefaults`. That adapter class overrides all 103 standard Java node visit methods to call `defaultAction()` — but it didn't override the 29 MVEL default methods on `GenericVisitor`, which still threw. When the solver traversed an expression tree looking for Java 16+ pattern variables and hit a `DrlNameExpr`, it crashed. Same problem with `NormalCompletionVisitor`. The fix: add 29 overrides to `GenericVisitorWithDefaults` and `VoidVisitorWithDefaults`, each delegating to `defaultAction()`. Identical pattern to the existing 103 standard overrides.

![Visitor adapter layer fix](images/515-visitor-adapter-fix.svg)

These two fixes brought the test count from fourteen errors plus one failure down to four errors and zero failures.

## The grammar ambiguity

The remaining four errors turned out to be something different entirely. The expression `((MyBean) map["bean"]).getVar()` was being parsed as an infix operator expression — left=`(MyBean)`, operator=`map`, right=`["bean"]` — instead of a cast with array access. The ANTLR4 grammar's `primary` rule matches `(MyBean)` as a parenthesized `NameExpr` before the `CastExpression` rule gets a chance, and then the `InfixOperatorExpression` rule (`expression identifier expression`) matches the rest.

I tried moving the cast rule before `primary` in the expression alternatives. It fixed the four failing tests but broke fourteen others — `(x + y)` and `(Math).method()` were now misinterpreted as casts. The classic Java cast-vs-parenthesized-expression ambiguity needs a semantic predicate or post-parse disambiguation, not simple reordering.

This is a pre-existing parser issue, not a #515 regression — the `InfixOperatorExpression` grammar rule predates this branch. The four tests were previously masked by the printer crash. Filed as #520.

## What's still open

The core goal — zero MVEL diff in base JavaParser files — is achieved. Test state: 2298 tests, 4 errors (all #520 grammar ambiguity), 0 failures.

Three gaps remain, two of them newly discovered:

**TypeExtractor needs MVEL overrides (#521).** The `GenericVisitorWithDefaults` fix prevents crashes in visitor traversal — but `TypeExtractor` (the actual type resolver) only has one MVEL override: `visit(DrlNameExpr)`. Every other MVEL expression node that needs type resolution (`NullSafeFieldAccessExpr`, `BigDecimalLiteralExpr`, `ListCreationLiteralExpression`, etc.) will hit `DefaultVisitorAdapter`'s throwing default. Tests pass now because the rewriter converts MVEL nodes to Java before the resolver traverses them — but that's ordering luck, not correctness. This is the highest-risk open item.

**Extension node generators (#519).** PropertyGenerator, GetMetaModelGenerator, RemoveMethodGenerator don't process MVEL nodes. The generated property setters, `getMetaModel()`, `remove()`, and `replace()` methods were stripped. Extension equivalents are needed. This same generator work should also produce `GenericVisitorAdapter` and `VoidVisitorAdapter` overrides with proper child traversal — the `WithDefaults` adapters got manual overrides, but the `Adapter` classes still throw and need generated traversal code.

**Grammar ambiguity (#520).** The four cast-vs-infix parsing failures need a semantic predicate in the grammar or post-parse AST rewrite to disambiguate `(TypeName) var[index]` from `(expr) infixOp right`.
