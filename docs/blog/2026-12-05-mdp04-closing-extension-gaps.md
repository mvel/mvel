---
layout: post
title: "Closing the Extension Node Gaps"
date: 2026-12-05
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [javaparser-mvel, generators, grammar, symbol-solver, visitors, type-extractor]
series: issue-515-remove-mvel-drl-all-node-classes
---

# Closing the Extension Node Gaps

The [previous session's work](2026-12-05-mdp03-removing-mvel-from-javaparser-base.md) removed thirty MVEL/DRL nodes from JavaParser's base classes and generated extension visitors. That left four test errors and a list of follow-up issues. This session closes all of them.

## The generator gap

After #515 stripped `getMetaModel()` and `clone()` from all extension nodes (they referenced `JavaParserMetaModel` fields that no longer existed), those methods needed to come back — but pointing at `MvelMetaModel` and `DrlMetaModel` instead. Doing this by hand on thirty nodes is fragile and doesn't survive the next generator run.

I built `ExtensionNodeMethodsGenerator` — a new generator wired into `CoreGenerator.runExtensionGenerators()` alongside the existing extension generators. It iterates `MvelMetaModel` and `DrlMetaModel` node lists and generates two methods per non-abstract node:

```java
@Override public CompactWithExpressionMetaModel getMetaModel() {
    return MvelMetaModel.compactWithExpressionMetaModel;
}

@Override public CompactWithExpression clone() {
    return (CompactWithExpression) accept(CloneVisitor.create(), null);
}
```

![Extension generator pipeline](images/519-extension-generator-pipeline.svg)

One thing I didn't anticipate: running the base `PropertyGenerator` wipes and regenerates the `ObservableProperty` enum from base nodes only. The `IMPERFECT` constant I'd manually added for `InfixOperatorExpr` vanished. Extension node setters still lack `notifyPropertyChange` calls — the full `ExtensionPropertyGenerator` is a separate piece of work (#522) because it has to coordinate with the base PropertyGenerator's enum management.

## The grammar ambiguity

Four tests failed with "Unknown operator 'map'." The expression `((MyBean) map["bean"]).getVar()` was being misparsed as an `InfixOperatorExpr` — ANTLR matched `(MyBean)` as a parenthesized expression (via `primary` at precedence 16), then the `InfixOperatorExpression` rule consumed `(MyBean) map ["bean"]` as `expression identifier expression`.

This is the same cast ambiguity Java itself has. The standard Java grammar dodges it because `(Type) expr` and `(expr)` are disambiguated by what follows the closing paren — if the next thing can't start an expression, it must be a cast. But MVEL's InfixOperatorExpression rule makes `(MyBean) map [...]` a valid parse: `map` is the identifier, `["bean"]` is a list creation literal expression.

![Cast-vs-infix ambiguity](images/520-cast-infix-ambiguity.svg)

The fix lives in `InfixOperatorExpressionConverter` — the ANTLR-to-JavaParser AST converter. When the left side is `EnclosedExpr(NameExpr)` and the right side is a single-element `ListCreationLiteralExpression`, it produces `CastExpr + ArrayAccessExpr` instead of `InfixOperatorExpr`. Structural detection, no operator registry needed.

Getting the fix location right mattered. I first tried it in the rewriter (`MVELToJavaRewriter`), which correctly detected the pattern but failed because the reconstructed `NameExpr("map")` couldn't be resolved. The variable binding code is generated *before* the rewriter runs — the `VariableAnalyser` hadn't seen `map` as a variable reference because it was still an operator name in the InfixOperatorExpr at analysis time. Moving the detection to the converter (parse time) means the analyser sees the corrected AST and generates proper bindings.

## Layering the symbol resolver

TypeExtractor — the symbol solver's type resolution visitor — had 29 MVEL visit methods sitting directly in the base class. That's ~100 lines of fork diff on a file that otherwise tracks upstream cleanly. Same problem the visitors had before #515, just in a different subsystem.

The fix follows the same factory pattern as CloneVisitor: add `TypeExtractor.create()` and `setFactory()` to the base class, extract all MVEL overrides into `MvelTypeExtractor extends TypeExtractor`, register via `MVELCompiler` static init. The base TypeExtractor changes are generic infrastructure — zero MVEL references, suitable for upstream contribution. JavaParserFacade gets a one-line change: `new TypeExtractor(...)` → `TypeExtractor.create(...)`.

## Where it stands

2298 tests, zero errors. The base JavaParser files are clean of MVEL references across all three subsystems: visitors, metamodel, and symbol solver. The extension generators handle `getMetaModel()`, `clone()`, visitor defaults, and type casting utilities. The remaining generator gap — `notifyPropertyChange` in extension node setters — is filed as #522 but isn't causing failures: the observer pattern isn't used at MVEL3 runtime.

The fork diff reduction that #511 was designed for is now delivered. The next upstream JavaParser rebase should touch the base files only where upstream itself changed them.
